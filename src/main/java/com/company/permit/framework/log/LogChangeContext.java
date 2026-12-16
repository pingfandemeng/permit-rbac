package com.company.permit.framework.log;

/**
 * 保存当前请求中需要写入操作日志的修改前后值。
 * 由业务 Service 在完成旧值读取后设置，LogAspect 在方法结束后读取并清理。
 */
public final class LogChangeContext {

    private static final ThreadLocal<Change> HOLDER = new ThreadLocal<>();

    private LogChangeContext() {
    }

    public static void set(Object before, Object after) {
        HOLDER.set(new Change(before, after));
    }

    public static Change get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static final class Change {
        private final Object before;
        private final Object after;

        private Change(Object before, Object after) {
            this.before = before;
            this.after = after;
        }

        public Object getBefore() {
            return before;
        }

        public Object getAfter() {
            return after;
        }
    }
}
