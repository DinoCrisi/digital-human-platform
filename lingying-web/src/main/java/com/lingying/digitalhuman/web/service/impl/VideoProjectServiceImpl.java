package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.constant.FastVideoTrainingType;
import com.lingying.digitalhuman.common.constant.VideoProjectCreateType;
import com.lingying.digitalhuman.common.constants.MqTopicConstants;
import com.lingying.digitalhuman.common.enums.DigitalHumanProviderCodeEnum;
import com.lingying.digitalhuman.common.enums.PromptDictTypeEnum;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import com.lingying.digitalhuman.taskqueue.TaskQueueService;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypes;
import com.lingying.digitalhuman.common.enums.VideoProjectStatus;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.*;
import com.lingying.digitalhuman.core.mapstruct.VideoProjectConvert;
import com.lingying.digitalhuman.core.mq.MqProducer;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2PendingPayload;
import com.lingying.digitalhuman.core.mq.msg.FastVideoV2TrainingDonePayload;
import com.lingying.digitalhuman.core.mq.msg.LicenseTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.SalesCreativeVideoTaskPayload;
import com.lingying.digitalhuman.core.mq.msg.VideoGenerationTaskPayload;
import com.lingying.digitalhuman.core.salescreative.SalesCreativeConstants;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineCodec;
import com.lingying.digitalhuman.core.salescreative.SalesCreativePipelineContext;
import com.lingying.digitalhuman.core.vo.AssetTrainingVideoVo;
import com.lingying.digitalhuman.core.vo.VideoProjectLibraryVo;
import com.lingying.digitalhuman.core.vo.VideoProjectTaskStatusVo;
import com.lingying.digitalhuman.core.vo.VideoProjectTaskVo;
import com.lingying.digitalhuman.integration.utils.VideoEstimationUtils;
import com.lingying.digitalhuman.web.mapper.VideoProjectMapper;
import com.lingying.digitalhuman.web.service.*;
import com.lingying.digitalhuman.core.support.VideoProjectRetrySupport;
import com.lingying.digitalhuman.taskqueue.TaskQueueTypeResolver;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
public class VideoProjectServiceImpl extends ServiceImpl<VideoProjectMapper, VideoProject> implements IVideoProjectService {

    @Resource
    private TaskQueueService taskQueueService;

    @Resource
    private IAssetTrainingFolderService folderService;
    @Resource
    IAssetTrainingVideoService trainingVideoService;
    @Resource
    IAssetVoiceService assetVoiceService;
    @Resource
    IAssetDigitalHumanService digitalHumanService;

    @Resource
    private MqProducer mqProducer;
    @Resource
    VideoProjectConvert convert;
    @Resource
    IPromptDictService promptDictService;
    @Resource
    private RedissonClient redissonClient;

    DateTimeFormatter  formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter TRAINING_VIDEO_NAME_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyMMddHHmmss");
    private static final int MAX_BASE_NAME_LENGTH = 24;
    private static final String RESUME_ATTEMPT_PREFIX = "lingying:video-project:compensate-resume-attempt:";

    /**
     * 公共方法：校验项目是否存在，且是否属于当前用户
     *
     * @param projectId 视频项目ID
     * @return 校验通过后的视频项目实体
     */
    private VideoProject getAndCheckOwnership(Long projectId) {
        if (projectId == null) {
            throw BusinessException.error("项目ID不能为空");
        }
        VideoProject project = this.getById(projectId);
        if (project == null) {
            throw BusinessException.error("视频项目不存在");
        }
        if (!project.getUserId().equals(SecurityUtils.getUserId())) {
            throw BusinessException.error("无权限操作该项目");
        }
        return project;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void fastVideo(FastVideoProjectDto info) {
        Long userId = SecurityUtils.getUserId();

        if (info.getFolderId() == null) {
            throw BusinessException.error("请选择训练视频文件夹");
        }
        if (StrUtil.isBlank(info.getResultAudioUrl())) {
            throw BusinessException.error("缺少合成的音频结果");
        }
        AssetTrainingVideoVo trainingVideo = trainingVideoService.findSuitableVideo(
                new SuitableTrainingVideoFindDto().setFolderId(info.getFolderId())
        );

        // 2. 数据落库，状态设为"0-生成中"
        VideoProject project = new VideoProject();
        project.setUserId(userId);
        project.setTitle(resolveProjectTitle(info.getTitle()));
        project.setScriptText(info.getScriptText());
        project.setResultAudioUrl(info.getResultAudioUrl());
        project.setTrainingVideoId(trainingVideo.getId());
        project.setThirdpartyDhId(trainingVideo.getThirdpartyId());
        project.setDhProviderCode(resolveDhProviderCode(trainingVideo.getDhProviderCode()));
        project.setCreateType(VideoProjectCreateType.FAST);
        // 暂存生成参数，后续由消费者根据 folderId 动态匹配训练视频
        project.setStatus(VideoProjectStatus.QUEUED.getCode()); // 3 排队中
        project.setGeneratorTotalTime(VideoEstimationUtils.estimateGenerationTime(info.getVoiceDuration()));
        this.save(project);

        taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.GEN_VIDEO_FAST, project.getId(), 1,
                TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE);

        // 4. 发送任务给 MQ，调度中心消费者异步生成
        VideoGenerationTaskPayload payload = new VideoGenerationTaskPayload();
        payload.setSseId(SecurityUtils.getSseId());
        payload.setProjectId(project.getId());
        payload.setUserId(userId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.VIDEO_FAST_GENERATION_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 快速创作视频合成任务, projectId: {}", project.getId());
                } catch (Exception ex) {
                    // MQ投递失败不回滚数据库状态，仅打印错误日志，避免影响正常业务流转
                    log.error("快速创作事务已提交，但投递视频合成MQ失败, projectId: {}", project.getId(), ex);
                }
            }
        });

        log.info(">>>> 快速创作视频生成任务提交成功, projectId: {}", project.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String fastVideoV2(FastVideoProjectV2Dto info) {
        Long userId = SecurityUtils.getUserId();
        Integer type = info.getTrainingType();
        if (type == null) {
            throw BusinessException.error("请选择训练视频来源类型");
        }

        if (Objects.equals(type, FastVideoTrainingType.EXISTING)) {
            if (info.getTrainingVideoId() == null) {
                throw BusinessException.error("请选择训练视频");
            }
            Long reqVoiceId = info.getVoiceId();
            if (reqVoiceId == null || Objects.equals(reqVoiceId, FastVideoTrainingType.PLACEHOLDER_VOICE_ID)) {
                throw BusinessException.error("请选择音色");
            }

            AssetTrainingVideo tv = trainingVideoService.queryById(info.getTrainingVideoId());
            if (tv == null || !Objects.equals(tv.getUserId(), userId)) {
                throw BusinessException.error("训练视频不存在或无权使用");
            }
            if (tv.getTrainingStatus() == null || tv.getTrainingStatus() != 1) {
                throw BusinessException.error("训练视频未完成训练");
            }
            if (StrUtil.isBlank(tv.getThirdpartyId())) {
                throw BusinessException.error("训练视频无第三方模型信息，请重新训练");
            }
            AssetVoice voice = assetVoiceService.checkVoice(reqVoiceId);

            VideoProject project = new VideoProject();
            project.setUserId(userId);
            project.setTitle(resolveProjectTitle(info.getTitle()));
            project.setScriptText(info.getScriptText());
            project.setTrainingVideoId(tv.getId());
            project.setThirdpartyDhId(tv.getThirdpartyId());
            project.setVoiceId(voice.getId());
            project.setDhProviderCode(resolveDhProviderCode(tv.getDhProviderCode(), voice.getDhProviderCode()));
            project.setStatus(VideoProjectStatus.QUEUED.getCode());
            project.setResultAudioUrl(voice.getAudioUrl());
            project.setCreateType(VideoProjectCreateType.FAST);
            project.setFastTrainingSource(FastVideoTrainingType.EXISTING);
            int estSec = tv.getDuration() != null && tv.getDuration() > 0 ? tv.getDuration() : 60;
            project.setGeneratorTotalTime(VideoEstimationUtils.estimateGenerationTime(estSec));
            this.save(project);

            taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.GEN_VIDEO_FAST, project.getId(), 1,
                    TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE);

            Long persistedProjectId = project.getId();
            VideoGenerationTaskPayload payload = new VideoGenerationTaskPayload();
            payload.setSseId(SecurityUtils.getSseId());
            payload.setProjectId(project.getId());
            payload.setUserId(userId);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        mqProducer.send(MqTopicConstants.VIDEO_GENERATION_TASK, JSON.toJSONString(payload));
                        log.info(">>>> 快速创作V2(已有训练视频) 已投递常规视频生成, projectId: {}", persistedProjectId);
                    } catch (Exception ex) {
                        log.error("事务已提交，快速创作V2 投递 MQ 失败, projectId: {}", persistedProjectId, ex);
                    }
                }
            });
            log.info(">>>> 快速创作V2 提交成功(已有视频), projectId: {}", project.getId());
            return String.valueOf(project.getId());
        }

        if (Objects.equals(type, FastVideoTrainingType.NEW_UPLOAD)) {
            if (StrUtil.isBlank(info.getTrainingVideoName())) {
                throw BusinessException.error("请填写训练视频名称");
            }
            if (StrUtil.isBlank(info.getTrainingVideoUrl())) {
                throw BusinessException.error("请提供训练视频地址");
            }
            if (info.getTrainingVideoDuration() == null || info.getTrainingVideoDuration() <= 0) {
                throw BusinessException.error("请填写有效的训练视频时长");
            }
            if (info.getTrainingVideoFileSize() == null || info.getTrainingVideoFileSize() <= 0) {
                throw BusinessException.error("请填写有效的训练视频文件大小");
            }

            Long vId = info.getVoiceId();
            if (vId != null && vId > 0 && !Objects.equals(vId, FastVideoTrainingType.PLACEHOLDER_VOICE_ID)) {
                assetVoiceService.checkVoice(vId);
            }
            Integer saveFlag = info.getSaveTrainingVideoAndVoice();
            if (saveFlag != null && !Objects.equals(saveFlag, 0) && !Objects.equals(saveFlag, 1)) {
                throw BusinessException.error("saveTrainingVideoAndVoice 仅支持 0 或 1");
            }
            boolean saveUploadedAssets = !Objects.equals(saveFlag, 0);
            Long defaultFolderId = folderService.getOrCreateDefaultFolderId(userId);

            AssetTrainingVideoSaveDto saveDto = new AssetTrainingVideoSaveDto();
            saveDto.setFolderId(defaultFolderId);
            saveDto.setName(buildFastVideoTrainingName(info.getTrainingVideoName(), info.getTrainingVideoUrl()));
            saveDto.setVideoUrl(info.getTrainingVideoUrl().trim());
            saveDto.setDuration(info.getTrainingVideoDuration());
            saveDto.setFileSize(info.getTrainingVideoFileSize());
            saveDto.setIsTmp(saveUploadedAssets ? 0 : 1);
            Long newTrainingVideoId = trainingVideoService.addVideoReturnId(saveDto);

            VideoProject project = new VideoProject();
            project.setUserId(userId);
            project.setTitle(resolveProjectTitle(info.getTitle()));
            project.setScriptText(info.getScriptText());
            project.setTrainingVideoId(newTrainingVideoId);
            if (vId != null && vId > 0 && !Objects.equals(vId, FastVideoTrainingType.PLACEHOLDER_VOICE_ID)) {
                AssetVoice voiceEarly = assetVoiceService.checkVoice(vId);
                project.setVoiceId(voiceEarly.getId());
            }
            project.setDhProviderCode(DigitalHumanProviderCodeEnum.defaultProvider().getCode());
            project.setStatus(VideoProjectStatus.QUEUED.getCode());
            project.setGeneratorTotalTime(VideoEstimationUtils.estimateGenerationTime(info.getTrainingVideoDuration()));
            project.setCreateType(VideoProjectCreateType.FAST);
            project.setFastTrainingSource(FastVideoTrainingType.NEW_UPLOAD);
            this.save(project);

            taskQueueService.preDeductAndRecord(userId, TaskQueueTypes.GEN_VIDEO_FAST, project.getId(), 1,
                    TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE);

            FastVideoV2PendingPayload pending = new FastVideoV2PendingPayload();
            pending.setTrainingVideoId(newTrainingVideoId);
            pending.setProjectId(project.getId());
            pending.setUserId(userId);
            pending.setSseId(SecurityUtils.getSseId());
            if (vId != null && vId > 0 && !Objects.equals(vId, FastVideoTrainingType.PLACEHOLDER_VOICE_ID)) {
                pending.setOverrideVoiceId(vId);
            }

            Long persistedProjectId = project.getId();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        mqProducer.send(MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK,
                                JSON.toJSONString(pending));
                        log.info(">>>> 快速创作V2(新上传) 已创建视频训练任务 MQ, trainingVideoId={}, projectId={}",
                                newTrainingVideoId, persistedProjectId);
                    } catch (Exception ex) {
                        log.error("快速创作V2 待训练登记 MQ 投递失败 trainingVideoId={}, projectId={}",
                                newTrainingVideoId, persistedProjectId, ex);
                    }
                }
            });
            log.info(">>>> 快速创作V2 提交成功(新上传-待训练), projectId: {}, trainingVideoId: {}",
                    project.getId(), newTrainingVideoId);
            return String.valueOf(project.getId());
        }

        throw BusinessException.error("不支持的训练视频来源类型");
    }

    @Override
    public VideoProjectLibraryVo listProjects(VideoProjectQueryDto query) {
        String keyword = query.getKeyword();
        Integer timeOrder = query.getTimeOrder();
        timeOrder = (timeOrder == null) ? 0 : timeOrder;
        Long userId = SecurityUtils.getUserId();

        final int retentionDays = 30;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime upcomingWindowStart = now.minusDays(retentionDays);
        LocalDateTime upcomingWindowEnd = now.minusDays(retentionDays - 7);

        List<VideoProject> upcomingList = this.list(new LambdaQueryWrapper<VideoProject>()
                .like(StrUtil.isNotEmpty(keyword), VideoProject::getTitle, keyword)
                .eq(VideoProject::getUserId, userId)
                .gt(VideoProject::getCreatedAt, upcomingWindowStart)
                .le(VideoProject::getCreatedAt, upcomingWindowEnd)
                .orderByAsc(timeOrder == 1, VideoProject::getCreatedAt)
                .orderByDesc(timeOrder == 0, VideoProject::getCreatedAt));

        Page<VideoProject> page = query.toPage();

        LambdaQueryWrapper<VideoProject> videosQuery = new LambdaQueryWrapper<VideoProject>()
                .like(StrUtil.isNotEmpty(keyword), VideoProject::getTitle, keyword)
                .eq(VideoProject::getUserId, userId)
                .and(w -> w.isNull(VideoProject::getCreatedAt)
                        .or()
                        .le(VideoProject::getCreatedAt, upcomingWindowStart)
                        .or()
                        .gt(VideoProject::getCreatedAt, upcomingWindowEnd))
                .orderByAsc(timeOrder == 1, VideoProject::getCreatedAt)
                .orderByDesc(timeOrder == 0, VideoProject::getCreatedAt);
        Page<VideoProject> videoPage = this.page(page, videosQuery);

        VideoProjectLibraryVo libraryVo = new VideoProjectLibraryVo();
        libraryVo.setUpcomingVideos(convert.toVo(upcomingList));
        libraryVo.setVideos(convert.toVo(videoPage.getRecords()));
        libraryVo.setTotal(videoPage.getTotal());
        libraryVo.setCurrent(videoPage.getCurrent());
        libraryVo.setSize(videoPage.getSize());
        return libraryVo;
    }

    @Override
    public void deleteProject(VideoProjectDeleteDto info) {
        // 删除前先校验归属权
        VideoProject project = getAndCheckOwnership(info.getId());
        this.removeById(project.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public String genVideo(NormalVideoProjectDto info) {
        String emotionalPrompt = promptDictService.requirePromptValue(
                info.getVoiceToneId(), PromptDictTypeEnum.VOICE_TONE);

        VideoProject project = convert.toEntity(info);
        project.setTitle(resolveProjectTitle(info.getTitle()));
        project.setEmotionalTone(emotionalPrompt);
        project.setVoiceTone(emotionalPrompt);
        project.setVoiceSpeed(checkVoiceSpeed(project.getVoiceSpeed()));

        Long voiceId = project.getVoiceId();
        Long digitalHumanId = project.getDigitalHumanId();
        AssetVoice voice = assetVoiceService.checkVoice(voiceId);
        AssetDigitalHuman digitalHuman = digitalHumanService.checkDigitalHuman(digitalHumanId);

        project.setStatus(VideoProjectStatus.QUEUED.getCode());// 3 排队中
        project.setThirdpartyDhId(digitalHuman.getThirdpartyId());
        project.setDhProviderCode(resolveDhProviderCode(digitalHuman.getDhProviderCode()));
        project.setResultAudioUrl(voice.getAudioUrl());
        project.setCreateType(VideoProjectCreateType.NORMAL);
        this.save(project);
        taskQueueService.preDeductAndRecord(project.getUserId(), TaskQueueTypes.GEN_VIDEO_NORMAL, project.getId(), 1,
                TmpFeatureCodeEnum.GEN_VIDEO_NORMAL_CODE);
        Long videoId = project.getId();
        VideoGenerationTaskPayload payload = new VideoGenerationTaskPayload();
        payload.setSseId(SecurityUtils.getSseId());
        payload.setProjectId(project.getId());
        payload.setUserId(project.getUserId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    mqProducer.send(MqTopicConstants.VIDEO_GENERATION_TASK, JSON.toJSONString(payload));
                    log.info(">>>> 常规创作视频合成任务, projectId: {}", videoId);
                } catch (Exception ex) {
                    // MQ投递失败不回滚数据库状态，仅打印错误日志，避免影响正常业务流转
                    log.error("常规创作事务已提交，但投递视频合成MQ失败, projectId: {}", videoId, ex);
                }
            }
        });
        digitalHumanService.addUse(digitalHumanId, SecurityUtils.getUserId());
        log.info(">>>> 常规创作视频生成任务提交成功, projectId: {}", project.getId());
//        log.info(">>>> 常规创作视频生成任务提交成功, projectId: {}, 消耗点数: {}", project.getId(), costPoints);
        return String.valueOf(project.getId());
    }

    private String resolveProjectTitle(String title) {
        return StrUtil.isNotBlank(title) ? title.trim() : LocalDateTime.now().format(formatter);
    }

    /**
     * 检查语速是否合法
     *
     * @param:
     * @since: 2026/5/18
     */
    private BigDecimal checkVoiceSpeed(BigDecimal voiceSpeed) {

        // 1. 处理 null 的默认情况
        if (voiceSpeed == null) {
            return BigDecimal.ONE;
        }

        // 2. 校验：不能小于 0.5
        if (voiceSpeed.compareTo(new BigDecimal("0.5")) < 0) {
            throw BusinessException.error("语速配置无效，不能小于0.5倍: " + voiceSpeed);
        }

        // 3. 校验：最大只能是 2 倍
        if (voiceSpeed.compareTo(new BigDecimal("2")) > 0) {
            throw BusinessException.error("语速配置无效，最大不能超过2倍: " + voiceSpeed);
        }

        // 4. 校验：最多一位小数
        BigDecimal cleanSpeed = voiceSpeed.stripTrailingZeros();
        if (cleanSpeed.scale() > 1) {
            throw BusinessException.error("语速配置无效，最多只能有一位小数: " + voiceSpeed);
        }
        return cleanSpeed;
    }

    private String buildFastVideoTrainingName(String originalName, String trainingVideoUrl) {
        String trimmed = StrUtil.blankToDefault(StrUtil.trim(originalName), "training_video.mp4");
        int dotIdx = trimmed.lastIndexOf('.');
        String baseName = dotIdx > 0 ? trimmed.substring(0, dotIdx) : trimmed;
        String ext = dotIdx > 0 ? trimmed.substring(dotIdx) : "";
        if (StrUtil.isBlank(ext)) {
            ext = extractExtFromUrl(trainingVideoUrl);
        }
        if (StrUtil.isBlank(ext)) {
            ext = ".mp4";
        }
        String shortBaseName = StrUtil.maxLength(baseName, MAX_BASE_NAME_LENGTH);
        String timestamp = LocalDateTime.now().format(TRAINING_VIDEO_NAME_TIME_FORMATTER);
        String randomSuffix = UUID.randomUUID().toString().substring(0, 4);
        return shortBaseName + "_" + timestamp + "_" + randomSuffix + ext;
    }

    private String extractExtFromUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return "";
        }
        String path = url;
        int q = path.indexOf('?');
        if (q >= 0) {
            path = path.substring(0, q);
        }
        int hash = path.indexOf('#');
        if (hash >= 0) {
            path = path.substring(0, hash);
        }
        int lastSlash = path.lastIndexOf('/');
        String file = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
        int dot = file.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        String ext = file.substring(dot);
        return ext.matches("^\\.[A-Za-z0-9]{1,8}$") ? ext : "";
    }

    @Override
    public void editVideo(VideoProjectUpdateDto info) {
        Long id = info.getId();

        // 1. 校验数据存在性及越权访问
        getAndCheckOwnership(id);

        // 2. 如果 title 和 coverUrl 都为空，直接返回，避免执行无效的 DB 更新操作
        if (StrUtil.isBlank(info.getTitle()) && StrUtil.isBlank(info.getCoverUrl())) {
            return;
        }

        // 3. 动态构建更新字段，只有当入参有值时才 set 对应的列
        this.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, id)
                .set(StrUtil.isNotBlank(info.getTitle()), VideoProject::getTitle, info.getTitle())
                .set(StrUtil.isNotBlank(info.getCoverUrl()), VideoProject::getCoverUrl, info.getCoverUrl())
        );
    }

    @Override
    public VideoProjectTaskVo videoTask(VideoProjectTaskDto info) {
        Long id = info.getId();
        VideoProject video = this.getById(id);
        if (video == null) {
            throw BusinessException.error("视频已被删除或不存在");
        }
        return convert.toTaskVo(video);
    }

    @Override
    public List<VideoProjectTaskStatusVo> listTaskStatus(TaskStatusBatchQueryDto query) {
        if (query == null || CollUtil.isEmpty(query.getIds())) {
            return List.of();
        }
        List<Long> ids = query.getIds().stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (CollUtil.isEmpty(ids)) {
            return List.of();
        }
        Long userId = SecurityUtils.getUserId();
        List<VideoProject> list = this.list(new LambdaQueryWrapper<VideoProject>()
                .in(VideoProject::getId, ids)
                .eq(VideoProject::getUserId, userId));
        return convert.toTaskStatusVo(list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String retry(VideoProjectRetryDto info) {
        if (info == null || info.getProjectId() == null) {
            throw BusinessException.error("projectId 不能为空");
        }
        Long userId = SecurityUtils.getUserId();
        VideoProject project = getAndCheckOwnership(info.getProjectId());

        Integer status = project.getStatus();
        if (status != null && Objects.equals(status, VideoProjectStatus.SUCCESS.getCode())) {
            throw BusinessException.error("作品已生成成功，无需重试");
        }
        if (status != null && (Objects.equals(status, VideoProjectStatus.PROCESSING.getCode())
                || Objects.equals(status, VideoProjectStatus.QUEUED.getCode()))) {
            throw BusinessException.error("作品正在生成中/排队中，无需重试");
        }

        backfillProjectFieldsForRetry(project);

        String mode = StrUtil.blankToDefault(info.getMode(), VideoProjectRetrySupport.MODE_AUTO);
        String topic = VideoProjectRetrySupport.resolveTopic(project, mode);
        String scenario = VideoProjectRetrySupport.describeScenario(project, topic);
        validateRetryPrerequisites(project, topic);

        log.info(">>>> 作品重试开始 projectId={}, mode={}, createType={}, fastTrainingSource={}, scenario={}, topic={}, "
                        + "trainingVideoId={}, digitalHumanId={}, voiceId={}, thirdpartyDhIdPresent={}, resultAudioPresent={}",
                project.getId(), mode, project.getCreateType(), project.getFastTrainingSource(), scenario, topic,
                project.getTrainingVideoId(), project.getDigitalHumanId(), project.getVoiceId(),
                StrUtil.isNotBlank(project.getThirdpartyDhId()),
                StrUtil.isNotBlank(project.getResultAudioUrl()));

        // 失败重试：重置状态到 QUEUED，并清理失败信息/第三方任务信息
        LambdaUpdateWrapper<VideoProject> retryUpdate = new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, project.getId())
                .eq(VideoProject::getUserId, userId)
                .set(VideoProject::getStatus, VideoProjectStatus.QUEUED.getCode())
                .set(VideoProject::getReason, null)
                .set(VideoProject::getThirdpartyTaskId, null)
                .set(VideoProject::getGeneratorStartTime, null)
                .set(VideoProject::getVideoUrl, null)
                .set(VideoProject::getCoverUrl, null);
        if (Objects.equals(project.getCreateType(), VideoProjectCreateType.SALES_CREATIVE)) {
            SalesCreativePipelineContext ctx = SalesCreativePipelineCodec.parse(project.getPipelineContext());
            ctx.setBrollReady(false);
            ctx.setMainVideoReady(false);
            ctx.setMainVideoUrl(null);
            ctx.setBrollInserts(new java.util.ArrayList<>());
            ctx.setStage(SalesCreativePipelineContext.STAGE_INIT);
            retryUpdate.set(VideoProject::getPipelineContext, SalesCreativePipelineCodec.toJson(ctx));
            retryUpdate.set(VideoProject::getGeneratorTotalTime, SalesCreativeConstants.DEFAULT_GENERATOR_TOTAL_SECONDS);
        }
        boolean updated = this.update(retryUpdate);
        if (!updated) {
            throw BusinessException.error("重试失败：作品状态已变更，请刷新后重试");
        }
        redissonClient.getAtomicLong(RESUME_ATTEMPT_PREFIX + project.getId()).delete();

        // 重试时重新预扣点数：已退款则重新预扣，未结算则沿用之前的预扣
        String taskType = TaskQueueTypeResolver.resolveVideoProjectTaskType(project.getCreateType());
        String featureCode = switch (project.getCreateType()) {
            case VideoProjectCreateType.FAST -> TmpFeatureCodeEnum.GEN_VIDEO_FAST_CODE;
            case VideoProjectCreateType.SALES_CREATIVE -> TmpFeatureCodeEnum.COMPOSE_VIDEO_CODE;
            default -> TmpFeatureCodeEnum.GEN_VIDEO_NORMAL_CODE;
        };
        taskQueueService.rechargeForRetry(userId, taskType, project.getId(), 1, featureCode);

        String sseId = StrUtil.blankToDefault(info.getSseId(), SecurityUtils.getSseId());

        // 投递 MQ：fast/normal 共用 VideoGenerationTaskPayload；fast-v2 pending 需 FastVideoV2PendingPayload
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    if (Objects.equals(topic, MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK)) {
                        Long trainingVideoId = project.getTrainingVideoId();
                        AssetTrainingVideo tv = trainingVideoService.queryByIdAny(trainingVideoId);

                        FastVideoV2PendingPayload pending = new FastVideoV2PendingPayload();
                        pending.setTrainingVideoId(trainingVideoId);
                        pending.setProjectId(project.getId());
                        pending.setUserId(userId);
                        pending.setSseId(sseId);
                        pending.setOverrideVoiceId(resolveFastV2OverrideVoiceIdForRetry(project, tv));
                        mqProducer.send(topic, JSON.toJSONString(pending));

                        boolean trainingReady = tv != null
                                && Objects.equals(tv.getTrainingStatus(), 1)
                                && StrUtil.isNotBlank(tv.getThirdpartyId());
                        if (trainingReady) {
                            // 训练已完成：登记 pending 后补发 done，由 schedule 续跑补全 voiceId/resultAudioUrl 并投递视频生成
                            FastVideoV2TrainingDonePayload done = new FastVideoV2TrainingDonePayload();
                            done.setTrainingVideoId(trainingVideoId);
                            done.setSuccess(true);
                            mqProducer.send(MqTopicConstants.FAST_VIDEO_V2_TRAINING_DONE_TASK, JSON.toJSONString(done));
                            log.info(">>>> 作品重试 fast-v2：训练已就绪，已登记 pending 并投递训练结束 MQ projectId={}, trainingVideoId={}",
                                    project.getId(), trainingVideoId);
                        } else if (trainingVideoId != null) {
                            LicenseTaskPayload trainPayload = new LicenseTaskPayload();
                            trainPayload.setTaskId(String.valueOf(trainingVideoId));
                            trainPayload.setVideoId(trainingVideoId);
                            trainPayload.setNeedNotify(false);
                            trainPayload.setSseId(sseId);
                            mqProducer.send(MqTopicConstants.TRAINING_VIDEO_TASK, JSON.toJSONString(trainPayload));
                            log.info(">>>> 作品重试 fast-v2：已补投递训练任务 trainingVideoId={}, projectId={}",
                                    trainingVideoId, project.getId());
                        }
                    } else if (Objects.equals(topic, MqTopicConstants.SALES_CREATIVE_VIDEO_TASK)) {
                        SalesCreativeVideoTaskPayload payload = new SalesCreativeVideoTaskPayload();
                        payload.setSseId(sseId);
                        payload.setProjectId(project.getId());
                        payload.setUserId(userId);
                        mqProducer.send(topic, JSON.toJSONString(payload));
                    } else {
                        VideoGenerationTaskPayload payload = new VideoGenerationTaskPayload();
                        payload.setSseId(sseId);
                        payload.setProjectId(project.getId());
                        payload.setUserId(userId);
                        mqProducer.send(topic, JSON.toJSONString(payload));
                    }
                    log.info(">>>> 作品重试已投递 topic={}, projectId={}", topic, project.getId());
                } catch (Exception ex) {
                    log.error(">>>> 作品重试事务已提交，但投递 MQ 失败 topic={}, projectId={}",
                            topic, project.getId(), ex);
                }
            }
        });
        return String.valueOf(project.getId());
    }

    @Override
    public void replaceVideoUrlAfterBrollCompose(Long videoProjectId, String composedVideoUrl) {
        if (videoProjectId == null || StrUtil.isBlank(composedVideoUrl)) {
            return;
        }
        getAndCheckOwnership(videoProjectId);
        boolean updated = this.update(new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, videoProjectId)
                .set(VideoProject::getVideoUrl, composedVideoUrl.trim()));
        if (updated) {
            log.info(">>>> 销售创作台空镜合成成片已回写作品库, projectId={}", videoProjectId);
        }
    }

    private static String resolveDhProviderCode(String... codes) {
        if (codes != null) {
            for (String code : codes) {
                if (StrUtil.isNotBlank(code)) {
                    return DigitalHumanProviderCodeEnum.fromCode(code).getCode();
                }
            }
        }
        return DigitalHumanProviderCodeEnum.defaultProvider().getCode();
    }

    /**
     * 快速创作 v2 重试：仅当用户提交时显式选择了与训练视频绑定音色不同的音色，才作为 override。
     * 默认走训练视频训练后绑定的「原声」（可能为 isTmp=1），避免把 project.voiceId 误当成 override 导致音色不存在。
     */
    /**
     * 重试前校验：按 ID 加载关联素材（含已逻辑删除的临时训练视频/音色），避免误报「已删除」。
     */
    private void validateRetryPrerequisites(VideoProject project, String topic) {
        Long userId = SecurityUtils.getUserId();
        if (Objects.equals(topic, MqTopicConstants.FAST_VIDEO_V2_PENDING_REGISTER_TASK)) {
            Long trainingVideoId = project.getTrainingVideoId();
            if (trainingVideoId == null) {
                throw BusinessException.error("作品未关联训练视频，无法按新上传流程重试");
            }
            AssetTrainingVideo tv = trainingVideoService.queryByIdAny(trainingVideoId);
            if (tv == null) {
                throw BusinessException.error("关联的训练视频不存在，无法重试");
            }
            if (!Objects.equals(tv.getUserId(), userId)) {
                throw BusinessException.error("无权重试该作品关联的训练视频");
            }
            log.info(">>>> 作品重试 fast-v2-new-upload 训练视频快照 videoId={}, trainingStatus={}, "
                            + "thirdpartyIdPresent={}, isTmp={}, isDeleted={}, voiceId={}",
                    tv.getId(), tv.getTrainingStatus(), StrUtil.isNotBlank(tv.getThirdpartyId()),
                    tv.getIsTmp(), tv.getIsDeleted(), tv.getVoiceId());
            return;
        }
        if (Objects.equals(topic, MqTopicConstants.VIDEO_GENERATION_TASK)) {
            if (StrUtil.isBlank(project.getThirdpartyDhId())) {
                throw BusinessException.error("数字人模型信息缺失，无法重试，请重新选择数字人或训练视频");
            }
            if (StrUtil.isBlank(project.getResultAudioUrl())) {
                throw BusinessException.error("音色音频缺失，无法重试，请重新选择音色");
            }
        }
    }

    /**
     * 重试时从仍存于库中的关联素材（含 is_deleted=1 的临时数据）补全作品缺失字段。
     */
    private void backfillProjectFieldsForRetry(VideoProject project) {
        LambdaUpdateWrapper<VideoProject> wrapper = new LambdaUpdateWrapper<VideoProject>()
                .eq(VideoProject::getId, project.getId());
        boolean needUpdate = false;

        if (StrUtil.isBlank(project.getThirdpartyDhId()) && project.getTrainingVideoId() != null) {
            AssetTrainingVideo tv = trainingVideoService.queryByIdAny(project.getTrainingVideoId());
            if (tv != null && StrUtil.isNotBlank(tv.getThirdpartyId())) {
                wrapper.set(VideoProject::getThirdpartyDhId, tv.getThirdpartyId());
                project.setThirdpartyDhId(tv.getThirdpartyId());
                needUpdate = true;
                log.info(">>>> 作品重试补全 thirdpartyDhId projectId={}, trainingVideoId={}, isDeleted={}",
                        project.getId(), tv.getId(), tv.getIsDeleted());
            }
            if (StrUtil.isBlank(project.getResultAudioUrl()) && project.getVoiceId() == null
                    && tv != null && tv.getVoiceId() != null) {
                wrapper.set(VideoProject::getVoiceId, tv.getVoiceId());
                project.setVoiceId(tv.getVoiceId());
                needUpdate = true;
                log.info(">>>> 作品重试从训练视频补全 voiceId projectId={}, voiceId={}",
                        project.getId(), tv.getVoiceId());
            }
        }
        if (StrUtil.isBlank(project.getResultAudioUrl()) && project.getVoiceId() != null) {
            AssetVoice voice = assetVoiceService.queryByIdAny(project.getVoiceId());
            if (voice != null && StrUtil.isNotBlank(voice.getAudioUrl())) {
                wrapper.set(VideoProject::getResultAudioUrl, voice.getAudioUrl());
                project.setResultAudioUrl(voice.getAudioUrl());
                needUpdate = true;
                log.info(">>>> 作品重试补全 resultAudioUrl projectId={}, voiceId={}, isDeleted={}",
                        project.getId(), voice.getId(), voice.getIsDeleted());
            }
        }
        if (needUpdate) {
            this.update(wrapper);
        }
    }

    private static Long resolveFastV2OverrideVoiceIdForRetry(VideoProject project, AssetTrainingVideo tv) {
        Long projectVoiceId = project.getVoiceId();
        if (projectVoiceId == null || projectVoiceId <= 0
                || Objects.equals(projectVoiceId, FastVideoTrainingType.PLACEHOLDER_VOICE_ID)) {
            return null;
        }
        if (tv != null && tv.getVoiceId() != null && Objects.equals(projectVoiceId, tv.getVoiceId())) {
            return null;
        }
        return projectVoiceId;
    }

}