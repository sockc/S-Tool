package com.sockc.unicomhook;

import android.app.Activity;
import android.app.ComponentCaller;
import android.os.Build;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.Toast;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Explicit, bounded local diagnostic. No system-location changes, network, background location or disk. Explicit one-shot geo argument experiment. */
final class GoogleGeoDiagnostic {
    static final String METHOD = "google_geo_diagnostic_v1";
    static final int GPS_REFERENCE_REQUEST=4202;
    private static final long CAPTURE_MS=5*60_000L, RETAIN_MS=10*60_000L;
    private static final int LIMIT=16;
    private static long generation, captureUntil, retainUntil;
    private static final List<Event> events=new ArrayList<>();
    private static final List<GoogleGeoReferencePolicy.Sample> samples=new ArrayList<>();
    private static long startedAt;
    private static String armStage, correctionStatus="关闭", claimedStage;
    private static long armUntil;
    private static final List<String> checks=new ArrayList<>();
    private static final java.util.Set<Class<?>> callbackClasses=new java.util.HashSet<>();
    private static final ThreadLocal<Delivery> delivery=new ThreadLocal<>();
    private static final class Delivery { final Activity activity; final Delivery parent; final XC_MethodHook.MethodHookParam owner; final Intent original; final String raw; String corrected; boolean entered; Delivery(Activity a,Delivery p,XC_MethodHook.MethodHookParam o,Intent i){activity=a;parent=p;owner=o;original=i;raw=i.getDataString();} }
    private static void check(String stage,String reason){
        String line=stage+" · "+reason;
        if(!checks.isEmpty()&&checks.get(checks.size()-1).equals(line))return;
        if(checks.size()>=24)checks.remove(0);checks.add(line);
    }
    private static final Handler timer=new Handler(Looper.getMainLooper());
    private static GoogleGeoPolicy.Point reference;
    private static boolean installed;
    private static final class Event {
        final long time; final String stage,format; final GoogleGeoPolicy.Point point;
        Event(long time,String stage,String format,GoogleGeoPolicy.Point point){
            this.time=time;this.stage=stage;this.format=format;this.point=point;
        }
    }
    private static void resetCorrection(){armStage=null;armUntil=0;claimedStage=null;correctionStatus="关闭";checks.clear();}
    private static synchronized void expire(long now){
        if(armUntil!=0&&now>=armUntil){armStage=null;armUntil=0;correctionStatus="授权超时，未修改";}
        if(retainUntil!=0&&now>=retainUntil){events.clear();samples.clear();reference=null;captureUntil=retainUntil=0;generation++;resetCorrection();}
    }
    private static synchronized void start(){
        long now=SystemClock.elapsedRealtime();
        generation++; events.clear();samples.clear();reference=null;resetCorrection();startedAt=now;captureUntil=now+CAPTURE_MS;retainUntil=now+RETAIN_MS;
        final long id=generation;
        timer.postDelayed(()->{synchronized(GoogleGeoDiagnostic.class){if(generation==id)expire(SystemClock.elapsedRealtime());}},RETAIN_MS+100);
    }
    private static synchronized void stop(){captureUntil=0;if(armUntil!=0){armStage=null;armUntil=0;correctionStatus="采集停止，授权取消";}}
    private static synchronized void clear(){generation++;events.clear();samples.clear();reference=null;captureUntil=retainUntil=0;resetCorrection();}
    static synchronized long referenceSession(){
        expire(SystemClock.elapsedRealtime());return retainUntil!=0?generation:0;
    }
    static synchronized boolean addReferenceSample(long session,GoogleGeoReferencePolicy.Sample sample){
        expire(SystemClock.elapsedRealtime());
        if(generation!=session||retainUntil==0||sample==null||sample.first<startedAt)return false;
        if(samples.size()>=6)samples.remove(0);
        samples.add(sample);return true;
    }
    private static GoogleGeoReferencePolicy.Sample recentGps(long now){
        GoogleGeoReferencePolicy.Sample result=null;
        for(GoogleGeoReferencePolicy.Sample sample:samples){
            if(sample.representative.time<=now&&now-sample.representative.time<=GoogleGeoReferencePolicy.MAX_MATCH_MS
                    &&(result==null||sample.representative.time>result.representative.time))result=sample;
        }
        return result;
    }
    private static synchronized boolean arm(String stage){
        long now=SystemClock.elapsedRealtime();expire(now);
        if(captureUntil<=now||recentGps(now)==null)return false;
        armStage=stage;armUntil=Math.min(captureUntil,now+GoogleGeoCorrectionPolicy.ARM_MS);
        claimedStage=null;correctionStatus="单次授权待命："+stage;return true;
    }
    private static synchronized void disarm(){
        armStage=null;armUntil=0;claimedStage=null;correctionStatus="手动关闭";
    }
    // ConfigProvider is exported; authenticate Binder UID and never return stored locations.
    static synchronized Bundle call(Context context,String command,Bundle extras){
        Bundle result=new Bundle();
        try{
            if(context==null||extras==null)return result;
            String stage=extras.getString("stage");
            String pkg=GoogleGeoPolicy.OUT.equals(stage)?GoogleGeoPolicy.HUB:
                    GoogleGeoPolicy.IN.equals(stage)?GoogleGeoPolicy.MAPS:null;
            String[] caller=context.getPackageManager().getPackagesForUid(Binder.getCallingUid());
            if(pkg==null||caller==null||caller.length!=1||!Arrays.asList(caller).contains(pkg))return result;
            long now=SystemClock.elapsedRealtime();expire(now);
            if(captureUntil<=now)return result;
            if("gate".equals(command)){
                result.putLong("generation",generation);
                result.putBoolean("armed",stage.equals(armStage)&&armUntil>now);
                return result;
            }
            if(extras.getLong("generation",-1)!=generation)return result;
            if("claim".equals(command)){
                if(!stage.equals(armStage)||armUntil<=now)return result;
                GoogleGeoPolicy.Point raw=GoogleGeoPolicy.point(extras.getDouble("lat",Double.NaN),extras.getDouble("lon",Double.NaN));
                GoogleGeoReferencePolicy.Sample sample=recentGps(now);
                boolean verified=extras.getBoolean("sourceVerified");
                if(!verified){correctionStatus="来源未核验，保持原值";check(stage,"SOURCE_UNVERIFIED");return result;}
                if(sample==null){correctionStatus="GPS_REFERENCE_EXPIRED";check(stage,correctionStatus);return result;}
                if(raw==null||GoogleGeoPolicy.distance(raw,sample.representative.point)>50){correctionStatus="GPS_DISTANCE_REJECTED";check(stage,correctionStatus);return result;}
                if(!GoogleGeoCorrectionPolicy.authorize(armStage,stage,now,armUntil,verified,raw,sample==null?null:sample.representative.point)){
                    correctionStatus="DATUM_OR_REPEAT_REJECTED";check(stage,correctionStatus);return result;
                }
                armStage=null;armUntil=0;claimedStage=stage;
                correctionStatus="已消耗单次授权，等待 Hook 执行："+stage;
                result.putBoolean("granted",true);return result;
            }
            if("applied".equals(command)){
                if(stage.equals(claimedStage)){correctionStatus="已替换本次 geo 参数（地图结果待验证）："+stage;claimedStage=null;}
                return result;
            }
            if("skip".equals(command)||"trace".equals(command)){
                String endpoint=extras.getString("endpoint","");
                String reason=extras.getString("reason","");
                if(!Arrays.asList("SEND","INSTRUMENTATION","COLD_CREATE","ACTIVITY_CALLBACK").contains(endpoint)||
                    !Arrays.asList("SOURCE_UNAVAILABLE","SOURCE_OTHER","SOURCE_VERIFIED","TARGET_NOT_EXPLICIT","URI_UNSUPPORTED","INTENT_TYPE_UNSUPPORTED","CALLBACK_HOOK_READY","CALLBACK_HOOK_MISSING","CALLBACK_ENTERED","COLD_READ_ONLY","CALLBACK_RECEIVED_CORRECTED","CALLBACK_RETURNED","CALLBACK_THROWN","DISPATCH_CALLBACK_NOT_REACHED").contains(reason))return result;
                check(stage,endpoint+" · "+reason);
                if("skip".equals(command)&&stage.equals(armStage)&&armUntil>now)correctionStatus=endpoint+" · "+reason+"（保持原值）";
                return result;
            }
            if(!"event".equals(command))return result;
            String format=extras.getString("format","");
            if(!Arrays.asList("geo_q","geo_anchor","zero_anchor","unknown_geo","text_or_unknown_q","ambiguous_q","unsupported").contains(format))return result;
            GoogleGeoPolicy.Point p=extras.getBoolean("hasPoint")?
                    GoogleGeoPolicy.point(extras.getDouble("lat",Double.NaN),extras.getDouble("lon",Double.NaN)):null;
            if(("geo_q".equals(format)||"geo_anchor".equals(format))!=(p!=null))return result;
            if(!events.isEmpty()){
                Event prior=events.get(events.size()-1);
                if(prior.stage.equals(stage)&&prior.format.equals(format)&&now-prior.time<800&&
                        (prior.point==null?p==null:p!=null&&GoogleGeoPolicy.distance(prior.point,p)<0.01))return result;
            }
            if(events.size()>=LIMIT)events.remove(0);
            events.add(new Event(now,stage,format,p));
            return result;
        }catch(Throwable ignored){return result;}
    }
    static synchronized void install(String pkg,String process){
        if(installed||!GoogleGeoPolicy.targetProcess(pkg,process))return;
        installed=true;
        if(GoogleGeoPolicy.HUB.equals(pkg)){
            hook(Instrumentation.class,"execStartActivity",GoogleGeoPolicy.OUT);
            hook(Instrumentation.class,"execStartActivityAsCaller",GoogleGeoPolicy.OUT);
            hook(Activity.class,"startActivityForResult",GoogleGeoPolicy.OUT);
            hook(Activity.class,"startActivity",GoogleGeoPolicy.OUT);
            hook(ContextWrapper.class,"startActivity",GoogleGeoPolicy.OUT);
            hook(Activity.class,"startActivityIfNeeded",GoogleGeoPolicy.OUT);
            hook(Activity.class,"startActivityAsUser",GoogleGeoPolicy.OUT);
            hook(ContextWrapper.class,"startActivityAsUser",GoogleGeoPolicy.OUT);
            try{Class<?> cl=Class.forName("android.app.ContextImpl");hook(cl,"startActivity",GoogleGeoPolicy.OUT);hook(cl,"startActivityAsUser",GoogleGeoPolicy.OUT);}
            catch(Throwable ignored){}
        }else{
            hook(Instrumentation.class,"callActivityOnCreate",GoogleGeoPolicy.IN);
            hook(Instrumentation.class,"callActivityOnNewIntent",GoogleGeoPolicy.IN);
        }
    }
    private static void hook(Class<?> owner,String method,String stage){
        try{
            java.util.Set<?> installedHooks=XposedBridge.hookAllMethods(owner,method,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    try{
                        Context c=p.thisObject instanceof Context?(Context)p.thisObject:
                                p.args.length>0&&p.args[0] instanceof Context?(Context)p.args[0]:null;
                        if(c==null||!GoogleGeoPolicy.stageAllowed(c.getPackageName(),stage))return;
                        Intent intent=null;int intentIndex=-1;
                        for(int idx=0;idx<p.args.length;idx++)if(p.args[idx] instanceof Intent){intent=(Intent)p.args[idx];intentIndex=idx;break;}
                        if(GoogleGeoPolicy.IN.equals(stage)&&c instanceof Activity){
                            Activity a=(Activity)c;
                            if("callActivityOnCreate".equals(method)){
                                intent=a.getIntent();observe(c,intent,stage);
                                trace(c,stage,"COLD_CREATE","COLD_READ_ONLY",false,intent);
                                return;
                            }
                            if("callActivityOnNewIntent".equals(method)){
                                // Install only on the actual Activity class hierarchy; never on unrelated apps.
                                if(!isGeo(intent))return;
                                observe(c,intent,stage);
                                Bundle query=new Bundle();query.putString("stage",stage);
                                Bundle gate=c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"gate",query);
                                if(gate==null||gate.getLong("generation")<=0)return;
                                Delivery d=new Delivery(a,delivery.get(),p,intent);delivery.set(d);
                                trace(c,stage,"INSTRUMENTATION",source(c,p.args,false),false,intent);
                                trace(c,stage,"INSTRUMENTATION",installCallback(a.getClass())?"CALLBACK_HOOK_READY":"CALLBACK_HOOK_MISSING",false,intent);
                                return;
                            }
                        }
                        observe(c,intent,stage);
                        if(intentIndex>=0)maybeCorrect(c,intent,stage,"SEND",p,intentIndex);
                    }catch(Throwable ignored){/* fail open */}
                }
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(!GoogleGeoPolicy.IN.equals(stage)||!"callActivityOnNewIntent".equals(method))return;
                    Delivery d=delivery.get();
                    if(d!=null&&d.owner==p){
                        if(d.parent==null)delivery.remove();else delivery.set(d.parent);
                        try{if(!d.entered)trace(d.activity,stage,"INSTRUMENTATION","DISPATCH_CALLBACK_NOT_REACHED",false,d.original);}catch(Throwable ignored){}
                    }
                }
            });
            XposedBridge.log("GoogleGeo RC5 endpoint "+stage+" "+owner.getSimpleName()+"."+method+" count="+installedHooks.size());
        }catch(Throwable ignored){}
    }
    private static synchronized boolean installCallback(Class<?> type){
        boolean ready=false;
        for(Class<?> cl=type;cl!=null&&Activity.class.isAssignableFrom(cl);cl=cl.getSuperclass()){
            if(callbackClasses.contains(cl)){ready=true;continue;}
            try{
                java.util.Set<?> hooks=XposedBridge.hookAllMethods(cl,"onNewIntent",new XC_MethodHook(){
                    @Override protected void beforeHookedMethod(MethodHookParam p){
                        try{
                            Delivery d=delivery.get();
                            if(d==null||d.activity!=p.thisObject||p.args.length==0||!(p.args[0] instanceof Intent))return;
                            Intent i=(Intent)p.args[0];
                            if(!isGeo(i)||(!d.raw.equals(i.getDataString())&&(d.corrected==null||!d.corrected.equals(i.getDataString()))))return;
                            d.entered=true;
                            trace(d.activity,GoogleGeoPolicy.IN,"ACTIVITY_CALLBACK","CALLBACK_ENTERED",false,i);
                            if(d.corrected!=null&&d.corrected.equals(i.getDataString())){
                                trace(d.activity,GoogleGeoPolicy.IN,"ACTIVITY_CALLBACK","CALLBACK_RECEIVED_CORRECTED",false,i);
                                return;
                            }
                            maybeCorrect(d.activity,i,GoogleGeoPolicy.IN,"ACTIVITY_CALLBACK",p,0);
                            if(p.args[0]!=i&&p.args[0] instanceof Intent){
                                d.corrected=((Intent)p.args[0]).getDataString();
                                trace(d.activity,GoogleGeoPolicy.IN,"ACTIVITY_CALLBACK","CALLBACK_RECEIVED_CORRECTED",false,(Intent)p.args[0]);
                            }
                        }catch(Throwable ignored){}
                    }
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        try{
                            Delivery d=delivery.get();
                            if(d==null||d.activity!=p.thisObject||d.corrected==null||p.args.length==0||!(p.args[0] instanceof Intent))return;
                            Intent i=(Intent)p.args[0];
                            if(d.corrected.equals(i.getDataString()))
                                trace(d.activity,GoogleGeoPolicy.IN,"ACTIVITY_CALLBACK",p.hasThrowable()?"CALLBACK_THROWN":"CALLBACK_RETURNED",false,i);
                        }catch(Throwable ignored){}
                    }
                });
                if(!hooks.isEmpty()){callbackClasses.add(cl);ready=true;}
            }catch(Throwable ignored){}
        }
        return ready;
    }
    private static String source(Context c,Object[] args,boolean callback){
        if(Build.VERSION.SDK_INT<35)return "SOURCE_UNAVAILABLE";
        try{return Api35.source(c,args,callback);}catch(Throwable ignored){return "SOURCE_UNAVAILABLE";}
    }
    private static final class Api35 {
        static String source(Context c,Object[] args,boolean callback)throws android.content.pm.PackageManager.NameNotFoundException {
            ComponentCaller caller=null;
            if(callback&&c instanceof Activity){
                // The platform binds getCurrentCaller to the current onNewIntent delivery.
                // Do not fall back to an argument if the current identity is unavailable.
                caller=((Activity)c).getCurrentCaller();
            }else for(Object obj:args)if(obj instanceof ComponentCaller){caller=(ComponentCaller)obj;break;}
            if(caller==null)return "SOURCE_UNAVAILABLE";
            String pkg=caller.getPackage();int uid=caller.getUid();
            if(pkg==null||uid<0)return "SOURCE_UNAVAILABLE";
            return GoogleGeoPolicy.HUB.equals(pkg)&&c.getPackageManager().getPackageUid(GoogleGeoPolicy.HUB,0)==uid?
                   "SOURCE_VERIFIED":"SOURCE_OTHER";
        }
    }
    private static boolean isGeo(Intent i){
        return i!=null&&Intent.ACTION_VIEW.equals(i.getAction())&&i.getData()!=null&&"geo".equalsIgnoreCase(i.getData().getScheme());
    }
    private static void trace(Context c,String stage,String endpoint,String reason,boolean skip,Intent i){
        if(!isGeo(i))return;
        Bundle b=new Bundle();b.putString("stage",stage);
        Bundle gate=c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"gate",b);
        if(gate==null||gate.getLong("generation")<=0)return;
        b.putLong("generation",gate.getLong("generation"));b.putString("endpoint",endpoint);b.putString("reason",reason);
        c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,skip?"skip":"trace",b);
    }
    private static boolean explicitMaps(Context c,Intent i){
        if(i.getComponent()!=null)return GoogleGeoPolicy.MAPS.equals(i.getComponent().getPackageName())&&
                (i.getPackage()==null||GoogleGeoPolicy.MAPS.equals(i.getPackage()));
        return GoogleGeoPolicy.MAPS.equals(i.getPackage());
    }
    private static void maybeCorrect(Context c,Intent i,String stage,String endpoint,XC_MethodHook.MethodHookParam param,int idx){
        if(!isGeo(i))return;
        Bundle b=new Bundle();b.putString("stage",stage);
        Bundle gate=c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"gate",b);
        if(gate==null||!gate.getBoolean("armed"))return;
        b.putLong("generation",gate.getLong("generation"));
        String verdict=GoogleGeoPolicy.OUT.equals(stage)?(explicitMaps(c,i)?"SOURCE_VERIFIED":"TARGET_NOT_EXPLICIT"):source(c,param.args,true);
        trace(c,stage,endpoint,verdict,!"SOURCE_VERIFIED".equals(verdict),i);
        if(!"SOURCE_VERIFIED".equals(verdict))return;
        GoogleGeoCorrectionPolicy.Rewrite candidate=i.getSelector()!=null||i.getType()!=null||i.getClipData()!=null?null:GoogleGeoCorrectionPolicy.rewrite(i.getDataString());
        if(candidate==null){trace(c,stage,endpoint,"URI_UNSUPPORTED",true,i);return;}
        Class<?>[] declared=param.method instanceof java.lang.reflect.Method?
                ((java.lang.reflect.Method)param.method).getParameterTypes():null;
        if(declared==null||idx>=declared.length||declared[idx]!=Intent.class){
            trace(c,stage,endpoint,"INTENT_TYPE_UNSUPPORTED",true,i);return;
        }
        Intent replacement=new Intent(i).setData(Uri.parse(candidate.uri));
        b.putBoolean("sourceVerified",true);b.putDouble("lat",candidate.original.lat);b.putDouble("lon",candidate.original.lon);
        Bundle claim=c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"claim",b);
        if(claim==null||!claim.getBoolean("granted"))return;
        param.args[idx]=replacement;
        c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"applied",b);
    }
    private static void observe(Context c,Intent i,String stage){
        if(i==null||!Intent.ACTION_VIEW.equals(i.getAction())||i.getData()==null||!"geo".equalsIgnoreCase(i.getData().getScheme()))return;
        Bundle b=new Bundle();b.putString("stage",stage);
        Bundle gate=c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"gate",b);
        long id=gate==null?0:gate.getLong("generation");
        if(id<=0)return;
        if(GoogleGeoPolicy.OUT.equals(stage)){
            String target=i.getComponent()!=null?i.getComponent().getPackageName():i.getPackage();
            if(target==null){
                // A geo: VIEW may be implicit. Accept only an actual Maps resolution.
                // Do not capture arbitrary third-party launches or chooser payloads.
                ResolveInfo resolved=c.getPackageManager().resolveActivity(i,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                target=resolved==null||resolved.activityInfo==null?null:resolved.activityInfo.packageName;
            }
            if(!GoogleGeoPolicy.MAPS.equals(target))return;
        }
        GoogleGeoPolicy.Target t=GoogleGeoPolicy.parse(i.getDataString());
        b.putLong("generation",id);b.putString("format",t.format);
        b.putBoolean("hasPoint",t.point!=null);
        if(t.point!=null){b.putDouble("lat",t.point.lat);b.putDouble("lon",t.point.lon);}
        c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"event",b);
    }
    private static synchronized String report(boolean exact){
        long now=SystemClock.elapsedRealtime();expire(now);
        StringBuilder text=new StringBuilder("Google geo RC5 诊断（单次实验）\n");
        text.append("实验纠偏：").append(correctionStatus);
        if(armUntil>now)text.append(" · 剩余 ").append((armUntil-now+999)/1000).append(" 秒");
        text.append('\n');
        text.append(captureUntil>now?"采集中（剩余 "+((captureUntil-now+999)/1000)+" 秒）":"未采集").append('\n');
        if(events.isEmpty())text.append("暂无记录。请在 LSPosed 勾选两个 Google 应用并重启目标应用；开始诊断后从查找中心跳转地图。\n");
        for(String line:checks)text.append("  检查 · ").append(line).append('\n');
        text.append("本机 GPS 合格采样组数：").append(samples.size()).append("（仅本人设备参考）\n");
        for(GoogleGeoReferencePolicy.Sample sample:samples){
            text.append("  GPS +").append((sample.representative.time-startedAt)/1000).append("秒 · ").append(GoogleGeoReferencePolicy.quality(sample)).append('\n');
        }
        Event outgoing=null;
        for(Event e:events){
            text.append(e.stage).append(" · ").append(e.format).append(" · +").append((e.time-startedAt)/1000).append("秒\n");
            if(e.point!=null){
                if(exact)text.append("  坐标 ").append(e.point.format()).append('\n');
                if(reference!=null){
                    text.append("  原始相对参考点：").append(GoogleGeoPolicy.delta(reference,e.point)).append('\n');
                    GoogleGeoPolicy.Point f=GoogleGeoPolicy.forward(e.point),r=GoogleGeoPolicy.reverse(e.point);
                    if(f!=null)text.append("  WGS→GCJ 候选：").append(GoogleGeoPolicy.delta(reference,f)).append('\n');
                    if(r!=null)text.append("  GCJ→WGS 候选：").append(GoogleGeoPolicy.delta(reference,r)).append('\n');
                    text.append("  最接近：").append(GoogleGeoPolicy.best(e.point,reference)).append("（仅距离比较）\n");
                    if(f==null&&r==null)text.append("  不在近似计算范围或无法收敛。\n");
                }else{
                    GoogleGeoPolicy.Point f=GoogleGeoPolicy.forward(e.point),r=GoogleGeoPolicy.reverse(e.point);
                    if(f!=null)text.append("  WGS→GCJ 候选位移：").append(GoogleGeoPolicy.delta(e.point,f)).append('\n');
                    if(r!=null)text.append("  GCJ→WGS 候选位移：").append(GoogleGeoPolicy.delta(e.point,r)).append('\n');
                }
                if(GoogleGeoPolicy.IN.equals(e.stage))appendGpsComparison(text,e);
                if(GoogleGeoPolicy.OUT.equals(e.stage))outgoing=e;
                else if(outgoing!=null&&e.time-outgoing.time<=15_000)
                    text.append("  与最近发出坐标：").append(GoogleGeoPolicy.delta(outgoing.point,e.point)).append('\n');
            }else if(GoogleGeoPolicy.OUT.equals(e.stage))outgoing=null;
        }
        text.append("仅诊断或单次授权 geo: 跳转；双向候选是经验近似，参考点须对应同一目标。未确认坐标系或地图 Marker 渲染。");
        return text.toString();
    }
    private static void appendGpsComparison(StringBuilder text,Event e){
        GoogleGeoReferencePolicy.Match m=GoogleGeoReferencePolicy.match(samples,e.time);
        if(m.nearest==null){text.append("  GPS 对照：无75秒内的合格本机样本\n");return;}
        text.append("  GPS 对照：").append(m.bracketed?"前后均有合格样本，位置相近（仅本机）":"仅近邻样本或前后不稳定，证据不足").append('\n');
        if(m.before!=null&&m.after!=null)text.append(String.format(java.util.Locale.US,"  前后代表点距离 %.1f m\n",m.drift));
        GoogleGeoReferencePolicy.Sample n=m.nearest;
        text.append("  最近GPS时间差 ").append(GoogleGeoReferencePolicy.timing(n,e.time)).append("；").append(GoogleGeoReferencePolicy.quality(n)).append('\n');
        GoogleGeoPolicy.Point rawGps=n.representative.point, gcjGps=GoogleGeoPolicy.forward(rawGps);
        GoogleGeoPolicy.Point forward=GoogleGeoPolicy.forward(e.point),reverse=GoogleGeoPolicy.reverse(e.point);
        text.append("  以GPS原始数值（WGS假设）为基准：\n");
        appendCandidates(text,rawGps,e.point,forward,reverse);
        if(gcjGps!=null){
            text.append("  以GPS→GCJ近似参考为基准：\n");
            appendCandidates(text,gcjGps,e.point,forward,reverse);
        }
        text.append("  仅当跳转目标是本机且静止时适用；不能由距离判定地图内部坐标系。\n");
    }
    private static void appendCandidates(StringBuilder text,GoogleGeoPolicy.Point ref,GoogleGeoPolicy.Point raw,GoogleGeoPolicy.Point forward,GoogleGeoPolicy.Point reverse){
        text.append("    原始：").append(GoogleGeoPolicy.delta(ref,raw)).append('\n');
        if(forward!=null)text.append("    WGS→GCJ：").append(GoogleGeoPolicy.delta(ref,forward)).append('\n');
        if(reverse!=null)text.append("    GCJ→WGS：").append(GoogleGeoPolicy.delta(ref,reverse)).append('\n');
    }
    static void show(Activity activity){
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Google 定位诊断 RC5（默认关闭）")
                .setMessage(report(true)+"\n\n请只使用已获授权的共享位置。仅本机内存；采集 5 分钟，10 分钟清除。不读取姓名、链接全文或额外参数。")
                .setPositiveButton("开始新诊断",(d,w)->{start();show(activity);})
                .setNeutralButton("更多操作",(d,w)->actions(activity))
                .setNegativeButton("关闭",null).create();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        final long remaining;
        synchronized(GoogleGeoDiagnostic.class){remaining=retainUntil-SystemClock.elapsedRealtime();}
        if(remaining>0){Runnable close=dialog::dismiss;timer.postDelayed(close,remaining);dialog.setOnDismissListener(d->timer.removeCallbacks(close));}
    }
    private static void actions(Activity activity){
        String[] items={"停止采集并刷新","输入参考坐标（可选）","复制脱敏报告","清除全部记录","刷新","手动地图预览（最近接收坐标）","采集本机 GPS 参考（前台30秒）","实验纠偏（单次授权）","关闭实验纠偏"};
        new AlertDialog.Builder(activity).setTitle("定位诊断").setItems(items,(d,w)->{
            if(w==0)stop();
            if(w==1){referenceDialog(activity);return;}
            if(w==2){
                ClipboardManager cm=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Google geo 诊断",report(false)));
                    Toast.makeText(activity,"已复制脱敏报告",Toast.LENGTH_SHORT).show();}
            }
            if(w==3)clear();
            if(w==5){preview(activity);return;}
            if(w==6){activity.startActivityForResult(new Intent(activity,GoogleGeoReferenceActivity.class),GPS_REFERENCE_REQUEST);return;}
            if(w==7){experiment(activity);return;}
            if(w==8)disarm();
            show(activity);
        }).setNegativeButton("返回",(d,w)->show(activity)).show();
    }
    private static void experiment(Activity activity){
        new AlertDialog.Builder(activity).setTitle("单次 WGS→GCJ 实验")
                .setMessage("仅在中国大陆、手机静止、选择查找中心本机设备时使用。先采集合格本机GPS。授权有效60秒，仅一次，来源/坐标不符时不处理。不修改系统GPS或共享位置。")
                .setPositiveButton("选择入口",(d,w)->new AlertDialog.Builder(activity).setTitle("选择单一验证入口")
                        .setItems(new String[]{"查找中心发送端（优先）","Google Maps 接收端（仅系统提供已验证调用者）"},(x,k)->{
                            boolean ok=arm(k==0?GoogleGeoPolicy.OUT:GoogleGeoPolicy.IN);
                            if(!ok)Toast.makeText(activity,"请先开启采集并完成近期本机 GPS 参考",Toast.LENGTH_LONG).show();
                            show(activity);
                        }).setNegativeButton("取消",(x,k)->show(activity)).show())
                .setNegativeButton("取消",(d,w)->show(activity)).show();
    }
    private static void preview(Activity activity){
        final Event incoming;
        final long session;
        synchronized(GoogleGeoDiagnostic.class){
            expire(SystemClock.elapsedRealtime());
            Event recent=null;
            for(int i=events.size()-1;i>=0;i--){
                Event e=events.get(i);
                if(GoogleGeoPolicy.IN.equals(e.stage)){recent=e;break;}
            }
            incoming=recent;session=generation;
        }
        if(incoming==null||incoming.point==null){
            Toast.makeText(activity,"最近接收记录无数值坐标，请重新测试",Toast.LENGTH_SHORT).show();
            show(activity);return;
        }
        String[] labels={"原始坐标","WGS→GCJ 候选","GCJ→WGS 候选"};
        new AlertDialog.Builder(activity).setTitle("仅手动预览，不修改定位")
                .setItems(labels,(d,w)->{
                    GoogleGeoPolicy.Point selected;
                    synchronized(GoogleGeoDiagnostic.class){
                        expire(SystemClock.elapsedRealtime());
                        if(session!=generation||retainUntil==0){
                            Toast.makeText(activity,"诊断记录已失效",Toast.LENGTH_SHORT).show();return;
                        }
                        selected=w==0?incoming.point:w==1?GoogleGeoPolicy.forward(incoming.point):GoogleGeoPolicy.reverse(incoming.point);
                    }
                    if(selected==null){Toast.makeText(activity,"该候选不适用或无法收敛",Toast.LENGTH_SHORT).show();return;}
                    new AlertDialog.Builder(activity).setTitle("在 Google Maps 预览")
                            .setMessage("仅人工验证：地图居中模式只移动视图，尽量避免地点搜索匹配；图钉模式使用普通 geo 查询，可能吸附附近地点。两种方式均停止采集，不启动导航，不修改共享位置。")
                            .setPositiveButton("地图居中",(confirm,which)->openPreview(activity,session,selected,true))
                            .setNeutralButton("图钉搜索",(confirm,which)->openPreview(activity,session,selected,false))
                            .setNegativeButton("取消",null).show();
                }).setNegativeButton("返回",(d,w)->show(activity)).show();
    }
    private static void openPreview(Activity activity,long session,GoogleGeoPolicy.Point selected,boolean center){
                                synchronized(GoogleGeoDiagnostic.class){
                                    expire(SystemClock.elapsedRealtime());
                                    if(session!=generation||retainUntil==0){
                                        Toast.makeText(activity,"诊断记录已失效",Toast.LENGTH_SHORT).show();return;
                                    }
                                    stop();
                                }
                                try{
                                    activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(center?GoogleGeoPolicy.centerUri(selected):GoogleGeoPolicy.previewUri(selected))).setPackage(GoogleGeoPolicy.MAPS));
                                }catch(android.content.ActivityNotFoundException|SecurityException ignored){
                                    Toast.makeText(activity,"无法打开 Google Maps",Toast.LENGTH_SHORT).show();
                                }
    }
    private static void referenceDialog(Activity activity){
        EditText input=new EditText(activity);input.setSingleLine(true);input.setHint("纬度, 经度");
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("输入已知参考坐标")
                .setMessage("手动参考点坐标系由你确认；只计算距离和方向，不自动纠偏。").setView(input)
                .setPositiveButton("确认",(d,w)->{
                    GoogleGeoPolicy.Point p=GoogleGeoPolicy.pair(input.getText().toString());
                    synchronized(GoogleGeoDiagnostic.class){
                        expire(SystemClock.elapsedRealtime());
                        if(retainUntil!=0&&p!=null)reference=p;
                        else Toast.makeText(activity,"请先开始诊断并输入有效坐标",Toast.LENGTH_SHORT).show();
                    }
                    show(activity);
                }).setNegativeButton("取消",(d,w)->show(activity)).create();
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
