package com.youkeda.assistant.infrastructure.persistence.learning;

import com.youkeda.assistant.feature.learning.studycoach.StudyMilestoneRepository;
import com.youkeda.assistant.feature.learning.studycoach.StudyPlanRepository;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class JpaLearningPlanRepositoryAdapterTest {
    @Test
    void supportsClassBasedTransactionalProxy() {
        var target = new JpaLearningPlanRepositoryAdapter(
                mock(StudyPlanRepository.class), mock(StudyMilestoneRepository.class));
        var proxyFactory = new ProxyFactory(target);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice((MethodInterceptor) invocation -> invocation.proceed());

        assertTrue(AopUtils.isCglibProxy(proxyFactory.getProxy()));
    }
}
