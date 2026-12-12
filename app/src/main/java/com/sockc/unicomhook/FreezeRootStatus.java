package com.sockc.unicomhook;

import java.text.DateFormat;
import java.util.Date;

/** Last observed result, not a promise of permanent root authorization. */
final class FreezeRootStatus {
    private static volatile String status="尚未核验";
    private static volatile long at;
    private FreezeRootStatus(){}
    static synchronized String run(String command,int seconds)throws Exception{
        try{
            String result=RootCommandRunner.run(command,seconds);
            status="最近 Root 核验成功";at=System.currentTimeMillis();return result;
        }catch(RootCommandRunner.Failure e){
            status=message(e.reason);at=System.currentTimeMillis();throw e;
        }catch(Exception e){
            status="Root 执行异常，状态未知";at=System.currentTimeMillis();throw e;
        }
    }
    static String message(RootCommandRunner.Reason reason){
        switch(reason){
            case SU_NOT_FOUND:return "未找到 su";
            case ROOT_NOT_VERIFIED:return "未获授权或 Root 无法核验";
            case START_FAILED:return "Root 启动失败";
            case TIMEOUT:return "Root 命令超时，结果需复查";
            case OUTPUT_INCOMPLETE:return "Root 输出不完整，结果需复查";
            default:return "Root 命令执行失败";
        }
    }
    static synchronized String describe(){
        return at<=0?status:status+" · "+DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(at));
    }
}
