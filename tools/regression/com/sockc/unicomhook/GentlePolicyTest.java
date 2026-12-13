package com.sockc.unicomhook;

public final class GentlePolicyTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("gentle policy case "+(n+1));n++;}
    public static void main(String[] args){
        check(GentlePolicy.parse("RUN_ANY_IN_BACKGROUND: allow")==GentlePolicy.Mode.ALLOW);
        check(GentlePolicy.parse("RUN_ANY_IN_BACKGROUND: ignore; time=+1s ago")==GentlePolicy.Mode.IGNORE);
        check(GentlePolicy.parse("RUN_ANY_IN_BACKGROUND: deny")==GentlePolicy.Mode.DENY);
        check(GentlePolicy.parse("RUN_ANY_IN_BACKGROUND: default")==GentlePolicy.Mode.DEFAULT);
        check(GentlePolicy.parse("No operations.")==GentlePolicy.Mode.UNKNOWN);
        check(GentlePolicy.parse("No operations.\nDefault mode: allow")==GentlePolicy.Mode.ALLOW);
        check(GentlePolicy.noUidOverride("No operations.\nDefault mode: allow"));
        check(!GentlePolicy.noUidOverride("No operations."));
        check(!GentlePolicy.noUidOverride("RUN_ANY_IN_BACKGROUND: allow"));
        check(!GentlePolicy.noUidOverride("Uid mode: RUN_ANY_IN_BACKGROUND: ignore"));
        check(GentlePolicy.uidQuery(10344,0).equals("/system/bin/cmd appops get --user 0 10344 RUN_ANY_IN_BACKGROUND"));
        try{GentlePolicy.uidQuery(10344,10);throw new AssertionError("cross-user uid");}catch(IllegalArgumentException e){n++;}
        for(String bad:new String[]{null,"","Uid mode: RUN_ANY_IN_BACKGROUND: ignore","Uid mode: RUN_ANY_IN_BACKGROUND: allow\nRUN_ANY_IN_BACKGROUND: ignore","RUN_ANY_IN_BACKGROUND: foreground","RUN_ANY_IN_BACKGROUND: allow\nRUN_IN_BACKGROUND: deny","No operations.\nDefault mode: ignore","unexpected error","RUN_ANY_IN_BACKGROUND: allow; x\nextra"})
            check(GentlePolicy.parse(bad)==GentlePolicy.Mode.UNKNOWN);
        for(GentlePolicy.Mode a:GentlePolicy.Mode.values()){
            check(GentlePolicy.canApply(a)==(a==GentlePolicy.Mode.ALLOW||a==GentlePolicy.Mode.DEFAULT));
            for(GentlePolicy.Mode b:GentlePolicy.Mode.values())
                check(GentlePolicy.canRestore(a,b)==((a==GentlePolicy.Mode.ALLOW||a==GentlePolicy.Mode.DEFAULT)&&b==GentlePolicy.Mode.IGNORE));
        }
        check(GentlePolicy.command("com.example.app",0,null).equals("/system/bin/cmd appops get --user 0 com.example.app RUN_ANY_IN_BACKGROUND"));
        check(GentlePolicy.command("com.example.app",10,GentlePolicy.Mode.IGNORE).equals("/system/bin/cmd appops set --user 10 com.example.app RUN_ANY_IN_BACKGROUND ignore"));
        check(GentlePolicy.command("com.example.app",0,GentlePolicy.Mode.DEFAULT).endsWith("RUN_ANY_IN_BACKGROUND default"));
        for(String pkg:new String[]{"com.sockc.unicomhook","com.example.app;id","",null}){
            try{GentlePolicy.command(pkg,0,GentlePolicy.Mode.IGNORE);throw new AssertionError("unsafe package");}catch(IllegalArgumentException e){n++;}
        }
        try{GentlePolicy.command("com.example.app",-1,null);throw new AssertionError("unsafe user");}catch(IllegalArgumentException e){n++;}
        try{GentlePolicy.command("com.example.app",0,GentlePolicy.Mode.DENY);throw new AssertionError("unsafe mode");}catch(IllegalArgumentException e){n++;}
        System.out.println("PASS "+n+" gentle-mode exact AppOp parsing, conditional restore and command cases");
    }
}
