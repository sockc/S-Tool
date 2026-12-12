package com.sockc.unicomhook;

import java.util.regex.*;

/** Manual stop policy. Never changes suspended, enabled, AppOps or power policy. */
final class FreezePolicy {
    private FreezePolicy(){}
    static boolean eligible(String pkg,int uid,int user,boolean system,boolean own,boolean launchable,boolean protectedRole,String[] packages){
        return user>=0&&uid>=0&&uid/100000==user&&AppConfigPolicy.validPackage(pkg)
                &&FirewallPolicy.eligible(uid,system,own,pkg,packages)&&launchable&&!protectedRole;
    }
    static String stopCommand(String pkg,int user){
        if(!AppConfigPolicy.validPackage(pkg)||user<0||user>9999
                ||"com.sockc.unicomhook".equals(pkg))throw new IllegalArgumentException("目标应用无效");
        return "/system/bin/am force-stop --user "+user+" "+pkg;
    }
    static String inspectCommand(String pkg,int user){
        if(!AppConfigPolicy.validPackage(pkg)||user<0||user>9999)throw new IllegalArgumentException("目标应用无效");
        // Read only: exact package dump; user is selected by the parser, not by guessing User 0.
        return "/system/bin/dumpsys package "+pkg;
    }
    enum State { STOPPED, NOT_STOPPED, SUSPENDED, UNAVAILABLE, UNKNOWN }
    static State parse(String dump,int user){
        if(dump==null||user<0)return State.UNKNOWN;
        Pattern row=Pattern.compile("^\\s*User "+user+":\\s+(.+)$");
        State result=null;
        for(String line:dump.split("\\r?\\n")){
            Matcher m=row.matcher(line);
            if(!m.matches())continue;
            String value=m.group(1);
            // Other sections of dumpsys may include User N labels, but not package state.
            if(!value.contains("installed="))continue;
            if(result!=null)return State.UNKNOWN;
            Boolean installed=flag(value,"installed"),hidden=flag(value,"hidden"),
                    suspended=flag(value,"suspended"),stopped=flag(value,"stopped");
            Matcher enabled=Pattern.compile("(?:^|\\s)enabled=([0-9]+)(?=\\s|$)").matcher(value);
            if(installed==null||hidden==null||suspended==null||stopped==null||!enabled.find())return State.UNKNOWN;
            String mode=enabled.group(1);
            if(!installed||hidden||!("0".equals(mode)||"1".equals(mode)))result=State.UNAVAILABLE;
            else if(suspended)result=State.SUSPENDED;
            else result=stopped?State.STOPPED:State.NOT_STOPPED;
        }
        return result==null?State.UNKNOWN:result;
    }
    private static Boolean flag(String row,String key){
        Matcher m=Pattern.compile("(?:^|\\s)"+key+"=(true|false)(?=\\s|$)").matcher(row);
        if(!m.find())return null;
        boolean value="true".equals(m.group(1));
        return m.find()?null:value;
    }
    static boolean canStop(State s){return s==State.NOT_STOPPED;}
}
