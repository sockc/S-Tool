package com.sockc.unicomhook;

import android.app.Activity;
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

/** Explicit, bounded local diagnostic. No system-location changes, network, background location or disk. Read-only observation and explicitly confirmed fresh map queries. */
final class GoogleGeoDiagnostic {
    static final String METHOD = "google_geo_diagnostic_v1";
    static final int GPS_REFERENCE_REQUEST=4202;
    private static final long CAPTURE_MS=5*60_000L, RETAIN_MS=10*60_000L;
    private static final int LIMIT=16;
    private static long generation, captureUntil, retainUntil;
    private static final List<Event> events=new ArrayList<>();
    private static final List<GoogleGeoReferencePolicy.Sample> samples=new ArrayList<>();
    private static long startedAt;
    private static Event comparison;
    private static long comparisonUntil;
    private static int pinMask,centerMask;
    private static String visualResult="未填写";
    private static boolean colocated;
    private static String probeScene;
    private static final java.util.Map<String,Integer> probeCounts=new java.util.LinkedHashMap<>();
    private static void resetProbe(){probeScene=null;probeCounts.clear();}
    private static synchronized void startProbe(String scene){
        start();probeScene=scene;long now=SystemClock.elapsedRealtime();captureUntil=now+GoogleGeoProbePolicy.WINDOW_MS;
    }
    private static final String QUICK_PREFS="google_geo_local_options", QUICK_KEY="quick_shared_enabled";
    private static boolean quickSession,quickConsumed;
    private static Event quickTarget;
    private static String quickStatus="未启动";
    private static boolean quickEnabled(Context c){return c.getSharedPreferences(QUICK_PREFS,Context.MODE_PRIVATE).getBoolean(QUICK_KEY,false);}
    private static void resetQuick(){quickSession=false;quickConsumed=false;quickTarget=null;quickStatus="未启动";}
    private static void resetComparison(){
        comparison=null;comparisonUntil=0;pinMask=centerMask=0;visualResult="未填写";colocated=false;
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
    private static synchronized void expire(long now){
        if(quickSession&&quickTarget==null&&captureUntil!=0&&now>=captureUntil){captureUntil=0;quickStatus="采集超时，请重新采集";}
        if(quickSession&&quickTarget!=null&&!quickConsumed&&now-quickTarget.time>GoogleGeoPreviewPolicy.QUICK_POINT_MS)quickStatus="坐标快照超时，请重新采集";
        if(comparisonUntil!=0&&now>=comparisonUntil){comparison=null;comparisonUntil=0;}
        if(retainUntil!=0&&now>=retainUntil){events.clear();samples.clear();reference=null;captureUntil=retainUntil=0;generation++;resetComparison();resetQuick();resetProbe();}
    }
    private static synchronized void start(){
        long now=SystemClock.elapsedRealtime();
        generation++; events.clear();samples.clear();reference=null;resetComparison();resetQuick();resetProbe();startedAt=now;captureUntil=now+CAPTURE_MS;retainUntil=now+RETAIN_MS;
        final long id=generation;
        timer.postDelayed(()->{synchronized(GoogleGeoDiagnostic.class){if(generation==id)expire(SystemClock.elapsedRealtime());}},RETAIN_MS+100);
    }
    private static synchronized void stop(){captureUntil=0;if(quickSession&&quickTarget==null&&!quickConsumed)quickStatus="采集已停止";}
    private static synchronized void startQuick(){
        long now=SystemClock.elapsedRealtime();generation++;events.clear();samples.clear();reference=null;resetComparison();resetQuick();resetProbe();
        quickSession=true;quickStatus="等待首次地图接收";startedAt=now;captureUntil=now+GoogleGeoPreviewPolicy.QUICK_CAPTURE_MS;retainUntil=now+GoogleGeoPreviewPolicy.QUICK_RETAIN_MS;
        long id=generation;timer.postDelayed(()->{synchronized(GoogleGeoDiagnostic.class){if(generation==id)expire(SystemClock.elapsedRealtime());}},GoogleGeoPreviewPolicy.QUICK_RETAIN_MS+100);
    }
    private static synchronized void clear(){generation++;events.clear();samples.clear();reference=null;captureUntil=retainUntil=0;resetComparison();resetQuick();resetProbe();}
    static synchronized long referenceSession(){
        expire(SystemClock.elapsedRealtime());return retainUntil!=0&&probeScene==null?generation:0;
    }
    static synchronized boolean addReferenceSample(long session,GoogleGeoReferencePolicy.Sample sample){
        expire(SystemClock.elapsedRealtime());
        if(probeScene!=null||generation!=session||retainUntil==0||sample==null||sample.first<startedAt)return false;
        if(samples.size()>=6)samples.remove(0);
        samples.add(sample);return true;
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
                result.putBoolean("probe",probeScene!=null);
                if(probeScene!=null)result.putLong("probeUntil",captureUntil);
                return result;
            }
            if(extras.getLong("generation",-1)!=generation)return result;
            if("probe".equals(command)){
                String code=extras.getString("code","");
                if(probeScene!=null&&GoogleGeoProbePolicy.allowed(stage,code))GoogleGeoProbePolicy.count(probeCounts,code);
                return result;
            }
            if(probeScene!=null||!"event".equals(command))return result;
            String format=extras.getString("format","");
            if(!Arrays.asList("geo_q","geo_anchor","zero_anchor","unknown_geo","text_or_unknown_q","ambiguous_q","unsupported").contains(format))return result;
            GoogleGeoPolicy.Point p=extras.getBoolean("hasPoint")?
                    GoogleGeoPolicy.point(extras.getDouble("lat",Double.NaN),extras.getDouble("lon",Double.NaN)):null;
            if(("geo_q".equals(format)||"geo_anchor".equals(format))!=(p!=null))return result;
            for(int k=events.size()-1;k>=0;k--){
                Event prior=events.get(k);if(now-prior.time>=800)break;
                if(prior.stage.equals(stage)&&prior.format.equals(format)&&
                        (prior.point==null?p==null:p!=null&&GoogleGeoPolicy.distance(prior.point,p)<0.01))return result;
            }
            if(events.size()>=LIMIT)events.remove(0);
            Event event=new Event(now,stage,format,p);events.add(event);
            if(quickSession&&GoogleGeoPolicy.IN.equals(stage)){
                quickTarget=event;captureUntil=0;quickStatus=GoogleGeoPreviewPolicy.eligible(stage,format,p,now,now,0)?"已锁定首个接收点，待用户确认":"首个接收点不支持纠偏，请重新采集";
            }
            return result;
        }catch(Throwable ignored){return result;}
    }
    static synchronized void install(String pkg,String process){
        if(installed||!GoogleGeoPolicy.targetProcess(pkg,process))return;
        installed=true;
        if(GoogleGeoPolicy.HUB.equals(pkg)){
            GoogleGeoMarkerProbe.install();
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
                        Intent intent=null;
                        for(Object arg:p.args)if(arg instanceof Intent){intent=(Intent)arg;break;}
                        if("callActivityOnCreate".equals(method)&&c instanceof Activity)intent=((Activity)c).getIntent();
                        observe(c,intent,stage,owner.getSimpleName()+"."+method);
                    }catch(Throwable ignored){/* observation only */}
                }
            });
            XposedBridge.log("GoogleGeo RC8 observation "+stage+" "+owner.getSimpleName()+"."+method+" count="+installedHooks.size());
        }catch(Throwable ignored){}
    }
    private static void observe(Context c,Intent i,String stage,String endpoint){
        if(i==null||!Intent.ACTION_VIEW.equals(i.getAction())||i.getData()==null)return;
        boolean geo="geo".equalsIgnoreCase(i.getData().getScheme());
        // Never inspect non-geo targets unless they explicitly target Maps from the scoped Hub.
        String explicit=i.getComponent()!=null?i.getComponent().getPackageName():i.getPackage();
        if(!geo&&!(GoogleGeoPolicy.OUT.equals(stage)&&GoogleGeoPolicy.MAPS.equals(explicit)))return;
        Bundle b=new Bundle();b.putString("stage",stage);
        Bundle gate=c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"gate",b);
        long id=gate==null?0:gate.getLong("generation");
        if(id<=0)return;
        boolean probe=gate.getBoolean("probe");
        if(GoogleGeoPolicy.OUT.equals(stage)){
            String target=explicit;
            if(target==null&&geo){
                ResolveInfo resolved=c.getPackageManager().resolveActivity(i,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                target=resolved==null||resolved.activityInfo==null?null:resolved.activityInfo.packageName;
            }
            if(probe){
                String route=GoogleGeoPolicy.MAPS.equals(target)?(geo?(explicit!=null?"GEO_EXPLICIT_MAPS":"GEO_RESOLVED_MAPS"):"NON_GEO_EXPLICIT_MAPS"):"GEO_OTHER_OR_UNRESOLVED";
                sendProbe(c,stage,id,route);
                sendProbe(c,stage,id,GoogleGeoProbePolicy.endpoint(endpoint));
                return;
            }
            if(!GoogleGeoPolicy.MAPS.equals(target)||!geo)return;
        }else if(probe){
            if(geo)sendProbe(c,stage,id,endpoint.endsWith("callActivityOnCreate")?"MAPS_GEO_COLD":"MAPS_GEO_WARM");
            return;
        }
        if(!geo)return;
        GoogleGeoPolicy.Target t=GoogleGeoPolicy.parse(i.getDataString());
        b.putLong("generation",id);b.putString("format",t.format);
        b.putBoolean("hasPoint",t.point!=null);
        if(t.point!=null){b.putDouble("lat",t.point.lat);b.putDouble("lon",t.point.lon);}
        c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"event",b);
    }
    static void sendProbe(Context c,String stage,long id,String code){
        if(code==null||!GoogleGeoProbePolicy.allowed(stage,code))return;
        Bundle b=new Bundle();b.putString("stage",stage);b.putLong("generation",id);b.putString("code",code);
        try{c.getContentResolver().call(ConfigProvider.CONTENT_URI,METHOD,"probe",b);}catch(Throwable ignored){}
    }
    private static synchronized String report(boolean exact){
        long now=SystemClock.elapsedRealtime();expire(now);
        StringBuilder text=new StringBuilder("Google geo RC8 诊断（共享位置 / 地图路径）\n");
        text.append("自动纠偏：关闭（仅用户确认后新查询）\n");
        if(quickSession){text.append("快捷状态：").append(quickStatus).append("\n");}
        text.append("对照记录：").append(comparison==null?"未锁定或已过期":"已锁定同一接收点 · 剩余 "+((comparisonUntil-now+999)/1000)+"秒").append('\n');
        text.append("图钉查询请求：").append(GoogleGeoPreviewPolicy.maskText(pinMask)).append("；居中请求：").append(GoogleGeoPreviewPolicy.maskText(centerMask)).append('\n');
        text.append("人工画面对照：").append(visualResult).append("（非自动渲染验证）\n");
        text.append(captureUntil>now?"采集中（剩余 "+((captureUntil-now+999)/1000)+" 秒）":"未采集").append('\n');
        if(probeScene!=null){
            text.append("地图路径专项：").append(probeScene).append("（只读，不采集 Marker 坐标）\n");
            if(probeCounts.isEmpty())text.append("  尚无探针记录，请重新进入查找中心地图。\n");
            for(java.util.Map.Entry<String,Integer> e:probeCounts.entrySet())text.append("  ").append(e.getKey()).append(" · ").append(e.getValue()).append('\n');
            text.append("  调用计数为限频样本，不代表设备数量；无法判断 Marker 归属或坐标系。\n");
        }
        if(events.isEmpty()&&probeScene==null)text.append("暂无记录。请在 LSPosed 勾选两个 Google 应用并重启目标应用；开始诊断后从查找中心跳转地图。\n");
        text.append("本机 GPS 可选采样组数：").append(samples.size()).append("（仅确认共享设备同处时用于对照）\n");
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
                if(GoogleGeoPolicy.IN.equals(e.stage)&&colocated&&e==comparison)appendGpsComparison(text,e);
                if(GoogleGeoPolicy.OUT.equals(e.stage))outgoing=e;
                else if(outgoing!=null&&e.time-outgoing.time<=15_000)
                    text.append("  与最近发出坐标：").append(GoogleGeoPolicy.delta(outgoing.point,e.point)).append('\n');
            }else if(GoogleGeoPolicy.OUT.equals(e.stage))outgoing=null;
        }
        text.append("仅观察 geo: 跳转与用户主动新查询。来源身份未确认；不修改共享位置、正常导航或设备 Marker。对照为历史快照，非实时定位。");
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
        text.append("  仅在共享设备与本机同处且静止时有参考价值；不能由距离判定地图内部坐标系。\n");
    }
    private static void appendCandidates(StringBuilder text,GoogleGeoPolicy.Point ref,GoogleGeoPolicy.Point raw,GoogleGeoPolicy.Point forward,GoogleGeoPolicy.Point reverse){
        text.append("    原始：").append(GoogleGeoPolicy.delta(ref,raw)).append('\n');
        if(forward!=null)text.append("    WGS→GCJ：").append(GoogleGeoPolicy.delta(ref,forward)).append('\n');
        if(reverse!=null)text.append("    GCJ→WGS：").append(GoogleGeoPolicy.delta(ref,reverse)).append('\n');
    }
    static void show(Activity activity){
        boolean enabled=quickEnabled(activity);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Google 定位诊断 RC8")
                .setMessage("共享位置快捷纠偏："+(enabled?"已开启（仍需确认）":"关闭")+"\n"+report(true)+"\n\n仅使用已获授权的共享位置。不保存位置或身份，不修改原跳转。")
                .setPositiveButton(enabled?"快捷纠偏":"开始新诊断",(d,w)->{if(quickEnabled(activity))quickAction(activity);else{start();show(activity);}})
                .setNeutralButton("更多操作",(d,w)->actions(activity))
                .setNegativeButton("关闭",null).create();
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        final long remaining;
        synchronized(GoogleGeoDiagnostic.class){remaining=retainUntil-SystemClock.elapsedRealtime();}
        if(remaining>0){Runnable close=dialog::dismiss;timer.postDelayed(close,remaining);dialog.setOnDismissListener(d->timer.removeCallbacks(close));}
    }
    private static void actions(Activity activity){
        String[] items={"共享位置快捷纠偏："+(quickEnabled(activity)?"已开启":"关闭"),"开始新 A/B 诊断","共享坐标 A/B 对照","记录人工画面对照结果","停止采集并刷新","输入参考坐标（可选）","复制脱敏报告","清除全部记录","刷新","采集本机 GPS 参考（可选，前台30秒）","查找中心内部地图路径诊断（新增）"};
        new AlertDialog.Builder(activity).setTitle("定位诊断").setItems(items,(d,w)->{
            if(w==0){quickSetting(activity);return;}
            if(w==1)start();
            if(w==2){preview(activity);return;}
            if(w==3){recordResult(activity);return;}
            if(w==4)stop();
            if(w==5){synchronized(GoogleGeoDiagnostic.class){if(probeScene!=null){Toast.makeText(activity,"地图路径诊断不读取参考坐标",Toast.LENGTH_SHORT).show();show(activity);return;}}referenceDialog(activity);return;}
            if(w==6){
                ClipboardManager cm=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Google geo 诊断",report(false)));Toast.makeText(activity,"已复制脱敏报告",Toast.LENGTH_SHORT).show();}
            }
            if(w==7)clear();
            if(w==10){probeDialog(activity);return;}
            if(w==9){synchronized(GoogleGeoDiagnostic.class){if(quickSession||probeScene!=null){Toast.makeText(activity,"此模式不使用GPS，请先开始 A/B 诊断",Toast.LENGTH_SHORT).show();show(activity);return;}} activity.startActivityForResult(new Intent(activity,GoogleGeoReferenceActivity.class),GPS_REFERENCE_REQUEST);return;}
            show(activity);
        }).setNegativeButton("返回",(d,w)->show(activity)).show();
    }
    private static void probeDialog(Activity activity){
        String[] scenes={"本机设备图标","其他本人设备图标","已授权共享对象 / 跳转"};
        new AlertDialog.Builder(activity).setTitle("查找中心地图路径诊断 · 120 秒")
            .setItems(scenes,(d,w)->new AlertDialog.Builder(activity).setTitle("确认专项场景")
                .setMessage("仅观察选定场景的公开 Maps SDK 接口、受限发送/接收路径计数；不会读取 Marker 坐标、标题、身份、设备列表或链接内容，不会修改地图。请只操作本人设备或已授权对象。若未命中，不代表没有内部 Marker。")
                .setPositiveButton("开始并打开查找中心",(q,k)->{startProbe(scenes[w]);returnToHub(activity);})
                .setNegativeButton("取消",(q,k)->show(activity)).show())
            .setNegativeButton("返回",(d,w)->show(activity)).show();
    }
    private static void quickSetting(Activity activity){
        boolean current=quickEnabled(activity);
        new AlertDialog.Builder(activity).setTitle("共享位置快捷纠偏")
            .setMessage(current?"关闭快捷入口，并清除当前快捷采集。A/B 诊断仍可使用。":"开启快捷入口。每次须主动启动限时采集、从查找中心打开已授权共享目标，再确认新地图查询。不自动修改原跳转，不需要本机GPS。")
            .setPositiveButton(current?"关闭":"开启",(d,w)->{
                if(!activity.getSharedPreferences(QUICK_PREFS,Context.MODE_PRIVATE).edit().putBoolean(QUICK_KEY,!current).commit()){
                    Toast.makeText(activity,"未能保存开关",Toast.LENGTH_SHORT).show();show(activity);return;
                }
                synchronized(GoogleGeoDiagnostic.class){if(quickSession)clear();}
                show(activity);
            }).setNegativeButton("取消",(d,w)->show(activity)).show();
    }
    private static void quickAction(Activity activity){
        if(!quickEnabled(activity)){show(activity);return;}
        final Event target;final long session;final boolean waiting;
        synchronized(GoogleGeoDiagnostic.class){
            long now=SystemClock.elapsedRealtime();expire(now);session=generation;
            target=quickSession&&!quickConsumed&&quickTarget!=null&&
                    GoogleGeoPreviewPolicy.quickEligible(quickTarget.stage,quickTarget.format,quickTarget.point,quickTarget.time,now)?quickTarget:null;
            waiting=quickSession&&quickTarget==null&&captureUntil>now;
        }
        if(target!=null){confirmQuick(activity,session,target);return;}
        if(waiting){
            new AlertDialog.Builder(activity).setTitle("等待共享目标")
                .setMessage("请从查找中心选择已授权的共享对象并打开 Google Maps，再返回此处。仅捕获本次采集的首个地图接收记录。")
                .setPositiveButton("打开查找中心",(d,w)->returnToHub(activity))
                .setNeutralButton("重新采集",(d,w)->beginQuick(activity))
                .setNegativeButton("返回",(d,w)->show(activity)).show();return;
        }
        beginQuick(activity);
    }
    private static void beginQuick(Activity activity){
        if(!quickEnabled(activity)){show(activity);return;}
        new AlertDialog.Builder(activity).setTitle("开始共享位置快捷采集")
            .setMessage("90 秒内从查找中心主动打开一个已获授权、位于中国大陆的共享对象。首个地图接收点将锁定，捕获后立即停止采集。不会自动纠偏。")
            .setPositiveButton("开始并打开查找中心",(d,w)->{
                if(!quickEnabled(activity)){show(activity);return;}
                startQuick();returnToHub(activity);
            }).setNegativeButton("取消",(d,w)->show(activity)).show();
    }
    private static void returnToHub(Activity activity){
        show(activity);
        try{
            Intent launch=activity.getPackageManager().getLaunchIntentForPackage(GoogleGeoPolicy.HUB);
            if(launch!=null)activity.startActivity(launch);
            else Toast.makeText(activity,"请手动打开查找中心",Toast.LENGTH_LONG).show();
        }catch(RuntimeException ignored){Toast.makeText(activity,"请手动打开查找中心",Toast.LENGTH_LONG).show();}
    }
    private static void confirmQuick(Activity activity,long session,Event target){
        long age=Math.max(0,(SystemClock.elapsedRealtime()-target.time)/1000);
        GoogleGeoPolicy.Point candidate=GoogleGeoPolicy.forward(target.point);
        if(candidate==null){show(activity);return;}
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("确认共享目标 · "+age+"秒前")
            .setMessage("请确认这就是刚才从查找中心主动打开的、已获授权且位于中国大陆的共享设备。来源身份未由系统核验。\n原始："+target.point.format()+"\n纠偏："+candidate.format()+"\n位移："+GoogleGeoPolicy.delta(target.point,candidate)+"\n仅新图钉查询，不启动导航、不刷新共享位置。")
            .setPositiveButton("打开纠偏位置",(d,w)->launchQuick(activity,session,target,1))
            .setNeutralButton("打开原始位置",(d,w)->launchQuick(activity,session,target,0))
            .setNegativeButton("取消",(d,w)->show(activity)).create();
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    private static void launchQuick(Activity activity,long session,Event target,int variant){
        final String uri;
        synchronized(GoogleGeoDiagnostic.class){
            long now=SystemClock.elapsedRealtime();expire(now);
            uri=GoogleGeoPreviewPolicy.quickQuery(quickEnabled(activity),true,quickConsumed,session==generation&&quickSession&&quickTarget==target,
                target.stage,target.format,target.point,target.time,now,variant);
            if(uri==null){Toast.makeText(activity,"记录失效或已使用，请重新采集",Toast.LENGTH_LONG).show();show(activity);return;}
            quickConsumed=true;captureUntil=0;quickStatus="已消耗本次快照，等待查询";
        }
        try{
            activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(uri)).setPackage(GoogleGeoPolicy.MAPS));
            synchronized(GoogleGeoDiagnostic.class){if(session==generation)quickStatus=(variant==1?"纠偏":"原始")+"地图查询已请求（画面待验证）";}
        }catch(RuntimeException ignored){
            synchronized(GoogleGeoDiagnostic.class){if(session==generation)quickStatus="查询失败，请重新采集";}
            Toast.makeText(activity,"无法打开 Google Maps",Toast.LENGTH_SHORT).show();
        }
        show(activity);
    }
    private static void preview(Activity activity){
        final Event incoming;final long session;final boolean locked;
        synchronized(GoogleGeoDiagnostic.class){
            long now=SystemClock.elapsedRealtime();expire(now);
            if(quickSession||probeScene!=null){Toast.makeText(activity,"当前专项与 A/B 诊断独立，请先开始新 A/B 诊断",Toast.LENGTH_LONG).show();show(activity);return;}
            locked=comparison!=null;Event recent=comparison;
            if(!locked)for(int i=events.size()-1;i>=0;i--){
                Event e=events.get(i);if(GoogleGeoPolicy.IN.equals(e.stage)){recent=e;break;}
            }
            incoming=recent;session=generation;
            if(incoming==null||!GoogleGeoPreviewPolicy.eligible(incoming.stage,incoming.format,incoming.point,incoming.time,now,locked?comparisonUntil:0)){
                Toast.makeText(activity,"没有近期可对照的数值接收记录，请开始新诊断并跳转共享设备",Toast.LENGTH_LONG).show();show(activity);return;
            }
        }
        if(locked){choosePreview(activity,session,incoming);return;}
        final boolean[] near={false};
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("确认同一共享目标")
                .setMessage("请确认最近接收记录确为你刚才主动打开的、已获授权共享设备位置。系统未提供来源身份。确认目标位于中国大陆；此处只比较原始坐标和经验转换候选，不修改原跳转。\n\n坐标快照："+incoming.point.format())
                .setPositiveButton("确认并锁定",(d,w)->{
                    synchronized(GoogleGeoDiagnostic.class){
                        long now=SystemClock.elapsedRealtime();expire(now);
                        if(session!=generation||retainUntil==0||!GoogleGeoPreviewPolicy.eligible(incoming.stage,incoming.format,incoming.point,incoming.time,now,0)||!events.contains(incoming)){
                            Toast.makeText(activity,"记录已过期，请重新采集",Toast.LENGTH_SHORT).show();return;
                        }
                        comparison=incoming;comparisonUntil=Math.min(retainUntil,now+GoogleGeoPreviewPolicy.COMPARE_MS);colocated=near[0];pinMask=centerMask=0;visualResult="未填写";stop();
                    }
                    choosePreview(activity,session,incoming);
                }).setNegativeButton("取消",(d,w)->show(activity)).create();
        // A separate optional checkbox avoids assuming another person's position from the phone GPS.
        android.widget.CheckBox cb=new android.widget.CheckBox(activity);
        cb.setText("共享设备与本机在同一位置且静止（启用可选GPS对照）");
        cb.setOnCheckedChangeListener((button,checked)->near[0]=checked);
        dialog.setView(cb);dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    private static void choosePreview(Activity activity,long session,Event incoming){
        GoogleGeoPolicy.Point f=GoogleGeoPolicy.forward(incoming.point);
        String delta=f==null?"不适用":GoogleGeoPolicy.delta(incoming.point,f);
        new AlertDialog.Builder(activity).setTitle("同一坐标 A/B 对照")
            .setItems(new String[]{"A 原始 · 图钉查询","B WGS→GCJ · 图钉查询（"+delta+"）","A 原始 · 地图居中","B WGS→GCJ · 地图居中"},(d,w)->{
                final boolean center=w>=2;final int variant=w%2;
                new AlertDialog.Builder(activity).setTitle("确认打开 Google Maps")
                    .setMessage((variant==0?"A 原始":"B WGS→GCJ 候选")+" · "+(center?"仅地图居中（没有图钉）":"普通图钉查询（可能匹配附近地点）")+"\n使用锁定的同一历史坐标；不启动导航、不修改原共享位置。请确认目标仍在原处。")
                    .setPositiveButton("打开",(q,k)->openPreview(activity,session,incoming,variant,center))
                    .setNegativeButton("取消",(q,k)->choosePreview(activity,session,incoming)).show();
            }).setNegativeButton("返回",(d,w)->show(activity)).show();
    }
    private static void openPreview(Activity activity,long session,Event incoming,int variant,boolean center){
        final String uri;
        synchronized(GoogleGeoDiagnostic.class){
            long now=SystemClock.elapsedRealtime();expire(now);
            if(session!=generation||comparison!=incoming||retainUntil==0||now>=comparisonUntil){Toast.makeText(activity,"对照已过期",Toast.LENGTH_SHORT).show();return;}
            uri=GoogleGeoPreviewPolicy.query(incoming.point,variant,center);
            if(uri==null){Toast.makeText(activity,"候选不适用",Toast.LENGTH_SHORT).show();return;}
            stop();
        }
        try{
            activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(uri)).setPackage(GoogleGeoPolicy.MAPS));
            synchronized(GoogleGeoDiagnostic.class){
                expire(SystemClock.elapsedRealtime());
                if(session==generation&&comparison==incoming){
                    if(center)centerMask|=1<<variant;else pinMask|=1<<variant;
                }
            }
        }catch(android.content.ActivityNotFoundException|SecurityException ignored){Toast.makeText(activity,"无法打开 Google Maps",Toast.LENGTH_SHORT).show();}
    }
    private static void recordResult(Activity activity){
        final long session;final Event target;final boolean pins,centers;
        synchronized(GoogleGeoDiagnostic.class){
            expire(SystemClock.elapsedRealtime());session=generation;target=comparison;
            pins=(pinMask&3)==3;centers=(centerMask&3)==3;
            if(target==null||!GoogleGeoPreviewPolicy.complete(pinMask,centerMask)){
                Toast.makeText(activity,"请先使用同一种模式完成 A/B 两次查询",Toast.LENGTH_LONG).show();show(activity);return;
            }
        }
        if(pins&&centers){
            new AlertDialog.Builder(activity).setTitle("选择实际对照模式")
                .setItems(new String[]{"图钉查询","地图居中"},(d,w)->recordResultMode(activity,session,target,w==0))
                .setNegativeButton("取消",(d,w)->show(activity)).show();
        }else recordResultMode(activity,session,target,pins);
    }
    private static void recordResultMode(Activity activity,long session,Event target,boolean pin){
        String[] choices={"A 原始更接近","B WGS→GCJ 更接近","两者都不准","无法判断"};
        new AlertDialog.Builder(activity).setTitle("人工画面对照 · "+(pin?"图钉":"居中")).setItems(choices,(d,w)->{
            synchronized(GoogleGeoDiagnostic.class){
                expire(SystemClock.elapsedRealtime());
                if(session==generation&&comparison==target&&((pin?pinMask:centerMask)&3)==3)
                    visualResult=(pin?"图钉":"居中")+" · "+choices[w];
            }
            show(activity);
        }).setNegativeButton("取消",(d,w)->show(activity)).show();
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
