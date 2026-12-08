package com.sockc.unicomhook.compat;

import java.lang.reflect.Member;

public abstract class XC_MethodHook {

    public static class MethodHookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;

        private Object result;
        private Throwable throwable;
        private boolean returnEarly;

        public Object getResult() {
            return result;
        }

        public void setResult(
                Object result
        ) {
            this.result = result;
            this.throwable = null;
            this.returnEarly = true;
        }

        public Throwable getThrowable() {
            return throwable;
        }

        public void setThrowable(
                Throwable throwable
        ) {
            this.throwable = throwable;
            this.returnEarly = true;
        }

        public boolean hasThrowable() {
            return throwable != null;
        }

        public boolean isReturnEarly() {
            return returnEarly;
        }

        static final class State {
            final Object[] args;
            final Object result;
            final Throwable throwable;
            final boolean early;
            State(MethodHookParam p) {
                args = p.args == null ? null : p.args.clone();
                result = p.result;
                throwable = p.throwable;
                early = p.returnEarly;
            }
        }

        State snapshot() { return new State(this); }

        void restore(State state) {
            args = state.args;
            result = state.result;
            throwable = state.throwable;
            returnEarly = state.early;
        }

        void resetReturnEarly() {
            returnEarly = false;
        }
    }

    public final class Unhook {
        private final XposedBridge.HookHandleWrapper handle;

        Unhook(
                XposedBridge.HookHandleWrapper handle
        ) {
            this.handle = handle;
        }

        public void unhook() {
            handle.unhook();
        }
    }

    protected void beforeHookedMethod(
            MethodHookParam param
    ) throws Throwable {
    }

    protected void afterHookedMethod(
            MethodHookParam param
    ) throws Throwable {
    }
}
