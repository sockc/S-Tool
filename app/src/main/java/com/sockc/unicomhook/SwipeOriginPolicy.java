package com.sockc.unicomhook;

/** Exact launcher source adapter. A launcher request is evidence, not proof of a human gesture. */
final class SwipeOriginPolicy {
    static final String COLOR_OS="com.android.launcher",ONE_UI="com.sec.android.app.launcher";
    private SwipeOriginPolicy(){}
    static boolean candidate(String pkg,String process,int sdk){
        return sdk>=29&&pkg!=null&&pkg.equals(process)&&(COLOR_OS.equals(pkg)||ONE_UI.equals(pkg));
    }
    static boolean single(int taskId,boolean returnedTrue,boolean threw){
        return taskId>=0&&returnedTrue&&!threw;
    }
    static boolean clearAll(boolean threw){return !threw;}
    // RC4B is read-only even for a successful launcher request.
    static boolean authorizeMutation(){return false;}
}
