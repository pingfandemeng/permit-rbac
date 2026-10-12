package com.company.permit.framework.dataperm;

import java.util.function.Supplier;

public final class DataScopeContext {
    private static final ThreadLocal<DataScopeInfo> HOLDER = new ThreadLocal<>();

    private DataScopeContext() {
    }

    public static void set(DataScopeInfo info) {
        HOLDER.set(info);
    }

    public static DataScopeInfo get() {
        return HOLDER.get();
    }

    public static void remove() {
        HOLDER.remove();
    }

    /**
     * 在不追加数据范围条件的情况下执行，仅用于「用户操作自己的记录」这类按会话身份取 ID、不接受请求传入 ID 的场景。
     * 自己的记录不一定落在自己的数据范围内（如「仅本人」按创建人过滤、无角色、自定义其它部门）。
     */
    public static <T> T callUnscoped(Supplier<T> action) {
        DataScopeInfo previous = HOLDER.get();
        DataScopeInfo all = new DataScopeInfo();
        all.setAll(true);
        HOLDER.set(all);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                HOLDER.remove();
            } else {
                HOLDER.set(previous);
            }
        }
    }
}
