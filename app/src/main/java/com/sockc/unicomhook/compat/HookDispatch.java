package com.sockc.unicomhook.compat;

import java.util.ArrayList;
import java.util.List;

/** One stable snapshot; isolate callback failures without swallowing target exceptions. */
final class HookDispatch {
    interface Original { Object call(Object[] args) throws Throwable; }
    interface ErrorSink { void report(XC_MethodHook hook, Throwable error); }

    static Object dispatch(XC_MethodHook.MethodHookParam p, List<XC_MethodHook> registered,
                           Original original, ErrorSink errors) throws Throwable {
        List<XC_MethodHook> snapshot = new ArrayList<>(registered);
        List<XC_MethodHook> completed = new ArrayList<>(snapshot.size());
        for (XC_MethodHook hook : snapshot) {
            XC_MethodHook.MethodHookParam.State prior = p.snapshot();
            try {
                hook.beforeHookedMethod(p);
                completed.add(hook);
            } catch (Throwable t) {
                p.restore(prior);
                report(errors, hook, t);
            }
            if (p.isReturnEarly()) break;
        }
        if (!p.isReturnEarly()) {
            try { p.setResult(original.call(p.args)); }
            catch (Throwable t) { p.setThrowable(t); }
            p.resetReturnEarly();
        }
        for (int i = completed.size() - 1; i >= 0; i--) {
            XC_MethodHook hook = completed.get(i);
            XC_MethodHook.MethodHookParam.State prior = p.snapshot();
            try { hook.afterHookedMethod(p); }
            catch (Throwable t) {
                p.restore(prior);
                report(errors, hook, t);
            }
        }
        if (p.hasThrowable()) throw p.getThrowable();
        return p.getResult();
    }

    private static void report(ErrorSink sink, XC_MethodHook hook, Throwable error) {
        try { sink.report(hook, error); } catch (Throwable ignored) {}
    }
}
