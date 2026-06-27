package com.lingying.digitalhuman.tmpfeaturelimit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.TmpUserFeatureLimit;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TmpUserFeatureLimitMapper extends BaseMapper<TmpUserFeatureLimit> {

    int insertIfNotExists(@Param("userId") Long userId,
                          @Param("featureCode") String featureCode,
                          @Param("maxLimit") Integer maxLimit);

    boolean hasRemaining(@Param("userId") Long userId,
                         @Param("featureCode") String featureCode);

    int tryConsumeOnce(@Param("userId") Long userId,
                       @Param("featureCode") String featureCode);

    int refundOne(@Param("userId") Long userId,
                  @Param("featureCode") String featureCode);
}
