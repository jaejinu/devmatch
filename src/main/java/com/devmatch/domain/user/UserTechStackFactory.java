package com.devmatch.domain.user;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/**
 * {@link UserTechStack} 는 P0 에서 정의되어 수정이 금지되어 있어 protected 기본 생성자를 가진다.
 * P2 에서는 서비스 레이어가 인스턴스를 생성해야 하므로 리플렉션 기반 팩토리를 제공한다.
 */
final class UserTechStackFactory {

    private UserTechStackFactory() {
    }

    static UserTechStack create(User user, TechStack techStack, Proficiency proficiency) {
        try {
            Constructor<UserTechStack> ctor = UserTechStack.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            UserTechStack uts = ctor.newInstance();
            setField(uts, "user", user);
            setField(uts, "techStack", techStack);
            setField(uts, "proficiency", proficiency);
            return uts;
        } catch (ReflectiveOperationException e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "failed to instantiate UserTechStack");
        }
    }

    private static void setField(Object target, String fieldName, Object value) throws ReflectiveOperationException {
        Field f = UserTechStack.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }
}
