package com.sockc.unicomhook.compat;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.libxposed.api.XposedInterface;

public final class XposedBridge {

    private static final String TAG =
            "S-Tool/Xposed";

    private static volatile XposedInterface xposedInterface;

    private static final Map<Member, Registration> HOOKS = new ConcurrentHashMap<>();
    private static final Object REGISTER_LOCK = new Object();

    private static final class Registration {
        final CopyOnWriteArrayList<XC_MethodHook> callbacks = new CopyOnWriteArrayList<>();
        XposedInterface.HookHandle handle;
    }

    private XposedBridge() {
    }

    public static void init(
            XposedInterface xposed
    ) {
        xposedInterface = xposed;
    }

    public static void log(
            String text
    ) {
        Log.i(
                TAG,
                text == null ? "" : text
        );
    }

    public static XC_MethodHook.Unhook hookMethod(
            Member member,
            XC_MethodHook callback
    ) {
        XposedInterface xposed =
                requireInterface();

        if (!(member instanceof Method)
                && !(member instanceof Constructor<?>)) {
            throw new IllegalArgumentException(
                    "Only Method/Constructor can be hooked"
            );
        }

        synchronized (REGISTER_LOCK) {
            Registration existing = HOOKS.get(member);
            if (existing != null) {
                existing.callbacks.add(callback);
                return callback.new Unhook(new HookHandleWrapper(member, callback, existing));
            }
            Registration registration = new Registration();
            registration.callbacks.add(callback);
            // Install a single native interceptor per Member. In-flight calls retain
            // their own immutable callback snapshot, even during registration changes.
            registration.handle = xposed.hook((java.lang.reflect.Executable) member)
                    .intercept(chain -> {
                        XC_MethodHook.MethodHookParam param = new XC_MethodHook.MethodHookParam();
                        param.method = (Member) chain.getExecutable();
                        param.thisObject = chain.getThisObject();
                        param.args = chain.getArgs().toArray(new Object[0]);
                        return HookDispatch.dispatch(param, registration.callbacks,
                                args -> chain.proceed(args),
                                (hook, error) -> log("回调异常已隔离 " + member.getName()
                                        + " " + hook.getClass().getSimpleName() + " "
                                        + error.getClass().getSimpleName()));
                    });
            HOOKS.put(member, registration);
            return callback.new Unhook(new HookHandleWrapper(member, callback, registration));
        }
    }

    public static Set<XC_MethodHook.Unhook> hookAllMethods(
            Class<?> hookClass,
            String methodName,
            XC_MethodHook callback
    ) {
        Set<XC_MethodHook.Unhook> unhooks =
                new HashSet<>();

        for (Method method
                : hookClass.getDeclaredMethods()) {
            if (!methodName.equals(
                    method.getName()
            )) {
                continue;
            }

            try {
                method.setAccessible(true);
            } catch (Throwable ignored) {
            }

            unhooks.add(
                    hookMethod(
                            method,
                            callback
                    )
            );
        }

        if (unhooks.isEmpty()) {
            throw new NoSuchMethodError(
                    hookClass.getName()
                            + "#"
                            + methodName
            );
        }

        return unhooks;
    }

    public static Object invokeOriginalMethod(
            Member method,
            Object thisObject,
            Object[] args
    ) throws Throwable {
        XposedInterface xposed =
                requireInterface();

        if (method instanceof Method) {
            Method target =
                    (Method) method;

            XposedInterface.Invoker<?, Method> invoker =
                    xposed.getInvoker(
                            target
                    );

            invoker.setType(
                    XposedInterface.Invoker.Type.ORIGIN
            );

            try {
                return invoker.invoke(
                        thisObject,
                        args
                );
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            }
        }

        if (method instanceof Constructor<?>) {
            Constructor<?> target =
                    (Constructor<?>) method;

            XposedInterface.CtorInvoker<?> invoker =
                    xposed.getInvoker(
                            target
                    );

            try {
                return invoker.newInstance(
                        args
                );
            } catch (InvocationTargetException exception) {
                throw exception.getCause();
            }
        }

        throw new IllegalArgumentException(
                "Unsupported member type: "
                        + method
        );
    }

    private static XposedInterface requireInterface() {
        XposedInterface value =
                xposedInterface;

        if (value == null) {
            throw new IllegalStateException(
                    "libxposed interface not initialized"
            );
        }

        return value;
    }

    static final class HookHandleWrapper {
        private final Member member;
        private final XC_MethodHook callback;
        private final Registration registration;
        private boolean removed;

        HookHandleWrapper(Member member, XC_MethodHook callback, Registration registration) {
            this.member = member;
            this.callback = callback;
            this.registration = registration;
        }

        void unhook() {
            synchronized (REGISTER_LOCK) {
                if (removed) return;
                removed = true;
                registration.callbacks.remove(callback);
                if (registration.callbacks.isEmpty() && HOOKS.get(member) == registration) {
                    try {
                        registration.handle.unhook();
                        HOOKS.remove(member, registration);
                    } catch (Throwable t) {
                        // Keep the empty registration so a subsequent hook does not
                        // stack a second native interceptor on an uncertain handle.
                        log("解除 Hook 失败 " + member.getName() + " " + t.getClass().getSimpleName());
                    }
                }
            }
        }
    }
}
