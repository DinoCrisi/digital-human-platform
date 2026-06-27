package com.lingying.digitalhuman.taskqueue;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.SysTaskQueue;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 任务队列（t_sys_task_queue）数据访问层。
 */
@Mapper
public interface SysTaskQueueMapper extends BaseMapper<SysTaskQueue> {

    /**
     * 根据任务类型和业务 ID 查询任务记录。
     *
     * @param taskType 任务类型
     * @param bizId    业务 ID
     * @return 任务记录，不存在时返回 null
     */
    SysTaskQueue selectByTaskBiz(@Param("taskType") String taskType, @Param("bizId") Long bizId);

    /**
     * CAS 方式更新结算状态。
     * 只有当当前 point_settled 与 expectedSettled 一致时才执行更新。
     *
     * @param taskType        任务类型
     * @param bizId           业务 ID
     * @param expectedSettled 期望的当前结算状态
     * @param newSettled      新的结算状态
     * @param newStatus       新的任务状态
     * @return 更新行数（0 表示 CAS 失败）
     */
    int updatePointSettledCas(@Param("taskType") String taskType,
                              @Param("bizId") Long bizId,
                              @Param("expectedSettled") int expectedSettled,
                              @Param("newSettled") int newSettled,
                              @Param("newStatus") int newStatus);

    /**
     * 查询超时未结算的文案占坑记录。
     *
     * @param minutes 超时分钟数
     * @param limit   返回条数上限
     * @return 超时未结算的文案记录列表
     */
    List<SysTaskQueue> selectUnrefundedCopywritingReservations(@Param("minutes") int minutes,
                                                               @Param("limit") int limit);
}
