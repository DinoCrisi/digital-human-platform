package com.lingying.digitalhuman.web.tmpfeaturelimit;

import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitUserIdProvider;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import org.springframework.stereotype.Component;

@Component
public class TmpFeatureLimitUserIdProviderImpl implements TmpFeatureLimitUserIdProvider {

    @Override
    public Long getCurrentUserId() {
        return SecurityUtils.getUserId();
    }
}

