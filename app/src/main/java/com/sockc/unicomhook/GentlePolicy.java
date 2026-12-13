package com.sockc.unicomhook;

import java.util.regex.*;

/** One package-scoped AppOp only. No reset-all, UID override, force-stop or polling. */
final class GentlePolicy {
    static final String OP="RUN_ANY_IN_BACKGROUND";
    enum Mode { ALLOW,DEFAULT,IGNORE,DENY,UNKNOWN }
    private GentlePolicy(){}
    static Mode parse(String output){
        if(output==null)return Mode.UNKNOWN;
        String s=output.trim();
        if(s.equals("No operations.\nDefault mode: allow"))return Mode.ALLOW;
        // Reject UID overrides, additional operations, warnings and unknown modes.
        Matcher m=Pattern.compile("^RUN_ANY_IN_BACKGROUND: (allow|default|ignore|deny)(?:; [^\\r\\n]{1,1000})?$").matcher(s);
        if(!m.matches())return Mode.UNKNOWN;
        return Mode.valueOf(m.group(1).toUpperCase(java.util.Locale.ROOT));
    }
    static boolean noUidOverride(String output){
        return output!=null&&output.trim().equals("No operations.\nDefault mode: allow");
    }
    static String uidQuery(int uid,int user){
        if(uid<10000||user<0||user>9999||uid/100000!=user)throw new IllegalArgumentException("invalid uid");
        return "/system/bin/cmd appops get --user "+user+" "+uid+" "+OP;
    }
    static boolean canApply(Mode before){return before==Mode.ALLOW||before==Mode.DEFAULT;}
    static boolean canRestore(Mode original,Mode current){return canApply(original)&&current==Mode.IGNORE;}
    static String command(String pkg,int user,Mode mode){
        if(!AppConfigPolicy.validPackage(pkg)||"com.sockc.unicomhook".equals(pkg)||user<0||user>9999)
            throw new IllegalArgumentException("invalid target");
        String prefix="/system/bin/cmd appops ";
        if(mode==null)return prefix+"get --user "+user+" "+pkg+" "+OP;
        if(mode!=Mode.IGNORE&&!canApply(mode))throw new IllegalArgumentException("unsupported mode");
        return prefix+"set --user "+user+" "+pkg+" "+OP+" "+mode.name().toLowerCase(java.util.Locale.ROOT);
    }
}
