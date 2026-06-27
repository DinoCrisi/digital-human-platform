package com.lingying.digitalhuman.taskqueue;

import com.lingying.digitalhuman.common.constants.LockKeyConstants;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.SysTaskQueue;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeUnit;

/**
 * 任务队列资源预扣与结算服务。
 * <p>
 * 提供任务资源的预扣、确认扣除、退款返还等核心能力。
 * settle / rechargeForRetry 共用 TASK_QUEUE_SETTLE 锁，避免与业务锁冲突。
 * </p>
 */
@Slf4j
@RequiredArgsConstructor
public class TaskQueueService {

    /** 结算锁最长等待时间（分钟） */
    private static final long SETTLE_LOCK_WAIT_MINUTES = 5;

    /** 任务队列 Mapper */
    private final SysTaskQueueMapper taskQueueMapper;
    /** 资源处理器（试用次数 or 真实点数） */
    private final TaskResourceHandler resourceHandler;
    /** Redisson 分布式锁客户端 */
    private final RedissonClient redissonClient;

    /**
     * 执行资源预扣并插入任务队列记录。
     *
     * @param userId      用户 ID
     * @param taskType    任务类型
     * @param bizId       业务 ID
     * @param amount      预扣数量
     * @param featureCode 功能编码
     */
    @Transactional(rollbackFor = Exception.class)
    public void preDeductAndRecord(Long userId, String taskType, Long bizId,
                                   int amount, String featureCode) {
        validatePreDeductArgs(userId, taskType, bizId, amount, featureCode);

        resourceHandler.preDeduct(userId, featureCode, amount);

        SysTaskQueue row = new SysTaskQueue();
        row.setUserId(userId);
        row.setTaskType(taskType);
        row.setBizId(bizId);
        row.setCostPoints(amount);
        row.setPointSettled(TaskQueuePointSettled.PRE_DEDUCTED);
        row.setResourceType(resourceHandler.resourceType());
        row.setFeatureCode(featureCode);
        row.setStatus(0);
        row.setRetryCount(0);
        taskQueueMapper.insert(row);

        log.info("【任务队列】资源预扣完成 taskType={} bizId={} 预扣数量={} featureCode={}",
                taskType, bizId, amount, featureCode);
    }

    /**
     * 将任务状态标记为处理中（从排队中 -> 处理中）。
     *
     * @param taskType 任务类型
     * @param bizId    业务 ID
     */
    public void markProcessing(String taskType, Long bizId) {
        if (!StringUtils.hasText(taskType) || bizId == null) {
            return;
        }
        int updated = taskQueueMapper.update(null, new LambdaUpdateWrapper<SysTaskQueue>()
                .eq(SysTaskQueue::getTaskType, taskType)
                .eq(SysTaskQueue::getBizId, bizId)
                .eq(SysTaskQueue::getStatus, SysTaskQueueStatus.QUEUED)
                .set(SysTaskQueue::getStatus, SysTaskQueueStatus.PROCESSING));
        if (updated > 0) {
            log.info("【任务队列】标记为处理中 taskType={} bizId={}", taskType, bizId);
        }
    }

    /**
     * 结算任务（简化版，不传实际消耗量）。
     *
     * @param taskType 任务类型
     * @param bizId    业务 ID
     * @param success  是否成功
     * @return 是否执行了结算
     */
    public boolean settle(String taskType, Long bizId, boolean success) {
        return settle(taskType, bizId, success, null);
    }

    /**
     * 结算任务。成功时确认消耗，失败时退还预扣资源。
     *
     * @param taskType     任务类型
     * @param bizId        业务 ID
     * @param success      是否成功
     * @param actualAmount 实际消耗量（成功时可选，为 null 则使用预扣量）
     * @return 是否执行了结算
     */
    public boolean settle(String taskType, Long bizId, boolean success, Integer actualAmount) {
        if (!StringUtils.hasText(taskType) || bizId == null) {
            return false;
        }
        String lockKey = LockKeyConstants.TASK_QUEUE_SETTLE.formatted(taskType, bizId);
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, SETTLE_LOCK_WAIT_MINUTES, TimeUnit.MINUTES);
            if (!acquired) {
                log.warn("【任务队列】结算跳过，锁被占用 taskType={} bizId={}", taskType, bizId);
                return false;
            }
            return doSettle(taskType, bizId, success, actualAmount);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("【任务队列】结算被中断 taskType={} bizId={}", taskType, bizId);
            return false;
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 重试时的重新预扣。如果记录不存在则全新预扣；已退款状态则重新预扣并更新。
     *
     * @param userId      用户 ID
     * @param taskType    任务类型
     * @param bizId       业务 ID
     * @param amount      预扣数量
     * @param featureCode 功能编码
     */
    public void rechargeForRetry(Long userId, String taskType, Long bizId,
                                 int amount, String featureCode) {
        if (!StringUtils.hasText(taskType) || bizId == null) {
            throw BusinessException.error("taskType/bizId 不能为空");
        }
        String lockKey = LockKeyConstants.TASK_QUEUE_SETTLE.formatted(taskType, bizId);
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;
        try {
            acquired = lock.tryLock(0, SETTLE_LOCK_WAIT_MINUTES, TimeUnit.MINUTES);
            if (!acquired) {
                throw BusinessException.error("任务结算进行中，请稍后重试");
            }
            doRechargeForRetry(userId, taskType, bizId, amount, featureCode);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BusinessException.error("重试预扣被中断");
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 执行重新预扣的内部逻辑。
     *
     * @param userId      用户 ID
     * @param taskType    任务类型
     * @param bizId       业务 ID
     * @param amount      预扣数量
     * @param featureCode 功能编码
     */
    private void doRechargeForRetry(Long userId, String taskType, Long bizId,
                                    int amount, String featureCode) {
        SysTaskQueue row = taskQueueMapper.selectByTaskBiz(taskType, bizId);
        if (row == null) {
            log.info("【任务队列】重试预扣：未找到记录，走全新预扣 taskType={} bizId={}", taskType, bizId);
            preDeductAndRecord(userId, taskType, bizId, amount, featureCode);
            return;
        }
        Integer settled = row.getPointSettled();
        if (settled == null || settled == TaskQueuePointSettled.PRE_DEDUCTED) {
            log.info("【任务队列】重试跳过预扣，仍处于预扣状态 taskType={} bizId={}", taskType, bizId);
            return;
        }
        if (settled == TaskQueuePointSettled.CONFIRMED) {
            throw BusinessException.error("任务已成功，无法重试扣次");
        }
        if (settled != TaskQueuePointSettled.REFUNDED) {
            throw BusinessException.error("任务结算状态异常，请刷新后重试");
        }

        resourceHandler.preDeduct(userId, featureCode, amount);
        int updated = taskQueueMapper.updatePointSettledCas(
                taskType, bizId, TaskQueuePointSettled.REFUNDED, TaskQueuePointSettled.PRE_DEDUCTED, SysTaskQueueStatus.QUEUED);
        if (updated == 0) {
            throw BusinessException.error("重试预扣失败：结算状态已变更");
        }
        SysTaskQueue patch = new SysTaskQueue();
        patch.setId(row.getId());
        patch.setCostPoints(amount);
        patch.setFeatureCode(featureCode);
        taskQueueMapper.updateById(patch);
        log.info("【任务队列】重试预扣完成 taskType={} bizId={} 预扣数量={}", taskType, bizId, amount);
    }

    /**
     * 执行结算的内部逻辑。
     *
     * @param taskType     任务类型
     * @param bizId        业务 ID
     * @param success      是否成功
     * @param actualAmount 实际消耗量
     * @return 是否执行了结算
     */
    private boolean doSettle(String taskType, Long bizId, boolean success, Integer actualAmount) {
        SysTaskQueue row = taskQueueMapper.selectByTaskBiz(taskType, bizId);
        if (row == null) {
            log.warn("【任务队列】结算未找到记录 taskType={} bizId={}", taskType, bizId);
            return false;
        }
        if (row.getPointSettled() == null || row.getPointSettled() != TaskQueuePointSettled.PRE_DEDUCTED) {
            log.info("【任务队列】结算跳过，状态已非预扣状态 taskType={} bizId={} pointSettled={}",
                    taskType, bizId, row.getPointSettled());
            return false;
        }

        int targetSettled = success ? TaskQueuePointSettled.CONFIRMED : TaskQueuePointSettled.REFUNDED;
        int targetStatus = success ? SysTaskQueueStatus.SUCCESS : SysTaskQueueStatus.FAILED;
        int updated = taskQueueMapper.updatePointSettledCas(
                taskType, bizId, TaskQueuePointSettled.PRE_DEDUCTED, targetSettled, targetStatus);
        if (updated == 0) {
            log.warn("【任务队列】结算 CAS 更新失败 taskType={} bizId={}", taskType, bizId);
            return false;
        }

        int reserved = row.getCostPoints() != null ? row.getCostPoints() : 1;
        String featureCode = row.getFeatureCode();
        Long userId = row.getUserId();
        if (success) {
            int actual = actualAmount != null ? actualAmount : reserved;
            resourceHandler.confirmDeduct(userId, featureCode, reserved, actual);
            log.info("【任务队列】结算成功 taskType={} bizId={} 预扣量={} 实际消耗={}",
                    taskType, bizId, reserved, actual);
        } else {
            resourceHandler.refund(userId, featureCode, reserved);
            log.info("【任务队列】结算退款 taskType={} bizId={} 退还数量={}", taskType, bizId, reserved);
        }
        return true;
    }

    /**
     * 若任务队列有记录，则校验当前用户是否为任务发起人（防越权轮询）。
     */
    public void assertTaskOwnerIfRecorded(Long userId, String taskType, Long bizId) {
        if (userId == null || !StringUtils.hasText(taskType) || bizId == null) {
            return;
        }
        SysTaskQueue row = taskQueueMapper.selectByTaskBiz(taskType, bizId);
        if (row != null && !userId.equals(row.getUserId())) {
            throw BusinessException.error("图片任务不存在或已删除");
        }
    }

    /**
     * 校验预扣参数合法性。
     *
     * @param userId      用户 ID
     * @param taskType    任务类型
     * @param bizId       业务 ID
     * @param amount      预扣数量
     * @param featureCode 功能编码
     */
    private static void validatePreDeductArgs(Long userId, String taskType, Long bizId,
                                              int amount, String featureCode) {
        if (userId == null) {
            throw BusinessException.error("userId 不能为空");
        }
        if (!StringUtils.hasText(taskType) || bizId == null) {
            throw BusinessException.error("taskType/bizId 不能为空");
        }
        if (amount <= 0) {
            throw BusinessException.error("预扣数量必须大于 0");
        }
        if (!StringUtils.hasText(featureCode)) {
            throw BusinessException.error("featureCode 不能为空");
        }
    }
}
