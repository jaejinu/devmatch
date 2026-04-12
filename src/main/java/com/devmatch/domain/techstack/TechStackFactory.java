package com.devmatch.domain.techstack;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/**
 * {@link TechStack} 는 P0 에서 정의되었고 소유 규칙상 수정할 수 없다.
 * 새 인스턴스를 만들려면 {@code protected} 기본 생성자 + private 필드를 리플렉션으로
 * 초기화하는 팩토리가 필요하다. (ddl-auto=validate 및 JPA 매핑을 그대로 유지.)
 */
final class TechStackFactory {

    private TechStackFactory() {
    }

    static TechStack create(String name, TechCategory category, String iconUrl) {
        try {
            Constructor<TechStack> ctor = TechStack.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            TechStack ts = ctor.newInstance();

            setField(ts, "name", name);
            setField(ts, "category", category);
            if (iconUrl != null) {
                setField(ts, "iconUrl", iconUrl);
            }
            return ts;
        } catch (ReflectiveOperationException e) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "failed to instantiate TechStack");
        }
    }

    private static void setField(Object target, String fieldName, Object value) throws ReflectiveOperationException {
        Field f = TechStack.class.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }
}
