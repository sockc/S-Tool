package com.sockc.unicomhook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Uses the installed root manager's normal su authorization. Never retries a launched command. */
final class RootCommandRunner {
    private static final String[] CANDIDATES={"su","/system/bin/su","/system/xbin/su","/sbin/su"};
    private static final String READY="S_TOOL_ROOT_OK_V1";
    private static final int MAX_OUTPUT=1024*1024;
    interface Launcher { Process start(String executable,String script)throws IOException; }
    enum Reason { SU_NOT_FOUND, START_FAILED, ROOT_NOT_VERIFIED, TIMEOUT, OUTPUT_INCOMPLETE, COMMAND_FAILED }
    static final class Failure extends IOException {
        final Reason reason;
        Failure(Reason r,String message,Throwable cause){super(message,cause);reason=r;}
    }
    private RootCommandRunner(){}
    static String run(String command,int seconds)throws Exception{
        return run(command,seconds,(executable,script)->new ProcessBuilder(executable,"-c",script).redirectErrorStream(true).start());
    }
    static String run(String command,int seconds,Launcher launcher)throws Exception{
        String script="[ \"$(id -u)\" = 0 ] || exit 77; printf '%s\\n' "+READY+"; "+command;
        Process process=null;
        IOException missing=null;
        for(String candidate:CANDIDATES){
            try{process=launcher.start(candidate,script);break;}
            catch(IOException e){
                if(!isMissing(e))throw new Failure(Reason.START_FAILED,"无法启动 Root 命令："+detail(e.getMessage()),e);
                missing=e;
            }
        }
        if(process==null)throw new Failure(Reason.SU_NOT_FOUND,"找不到 su，请检查 Root 管理器及 S-Tool 授权",missing);
        // Never try another su after launch, including denial, timeout or a failed mutation.
        final Process running=process;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        final boolean[] overflow={false},readFailed={false};
        Thread reader=new Thread(()->{
            try(InputStream in=running.getInputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){
                    if(out.size()+n<=MAX_OUTPUT)out.write(buffer,0,n);else overflow[0]=true;
                }
            }catch(IOException e){readFailed[0]=true;}
        },"S-Tool-root-output");
        reader.setDaemon(true);
        try{
            running.getOutputStream().close();
            reader.start();
            if(!running.waitFor(seconds,TimeUnit.SECONDS))
                throw new Failure(Reason.TIMEOUT,"Root 命令超时，规则状态需重新核验",null);
            reader.join(1000);
            if(reader.isAlive()||overflow[0]||readFailed[0])
                throw new Failure(Reason.OUTPUT_INCOMPLETE,"Root 命令输出不完整",null);
            String result=new String(out.toByteArray(),StandardCharsets.UTF_8);
            return decode(running.exitValue(),result);
        }finally{
            if(running.isAlive())running.destroyForcibly();
            if(reader.isAlive())reader.interrupt();
        }
    }
    static boolean isMissing(IOException e){
        String m=String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
        return m.contains("error=2,")||m.contains("enoent")||m.contains("no such file or directory");
    }
    static String decode(int exit,String result)throws Failure{
        String normalized=result.replace("\r\n","\n");
        int boundary=normalized.indexOf('\n');
        if(boundary<0||!READY.equals(normalized.substring(0,boundary))){
            throw new Failure(Reason.ROOT_NOT_VERIFIED,
                    "未取得或无法核验 Root 权限（退出码 "+exit+"），请检查授权："+detail(result),null);
        }
        String output=normalized.substring(boundary+1).trim();
        if(exit!=0)throw new Failure(Reason.COMMAND_FAILED,"Root 防火墙命令失败（"+exit+"）："+detail(output),null);
        return output;
    }
    private static String detail(String value){
        if(value==null)return "";
        String s=value.trim();return s.substring(0,Math.min(s.length(),300));
    }
}
