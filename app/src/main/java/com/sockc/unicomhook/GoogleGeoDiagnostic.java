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

/** Explicit, bounded local diagnostic. No modifications, network, background location or disk. */
final class GoogleGeoDiagnostic {
    static final String METHOD = "google_geo_diagnostic_v1";
    private static final long CAPTURE_MS=5*60_000L, RETAIN_MS=10*60_000L;
    private static final int LIMIT=16;
    private static long generation, captureUntil, retainUntil;
    private static final List<Event> events=new ArrayList<>();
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
        if(retainUntil!=0&&now>=retainUntil){events.clear();reference=null;captureUntil=retainUntil=0;generation++;}
    }
    private static synchronized void start(){
        long now=SystemClock.elapsedRealtime();
        generation++; events.clear();reference=null;captureUntil=now+CAPTURE_MS;retainUntil=now+RETAIN_MS;
        final long id=generation;
        timer.postDelayed(()->{synchronized(GoogleGeoDiagnostic.class){if(generation==id)expire(SystemClock.elapsedRealtime());}},RETAIN_MS+100);
    }
    private static synchronized void stop(){captureUntil=0;}
    private static synchronized void clear(){generation++;events.clear();reference=null;captureUntil=retainUntil=0;}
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
            if("gate".equals(command)){result.putLong("generation",generation);return result;}
            if(!"event".equals(command)||extras.getLong("generation",-1)!=generation)return result;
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
        }else{
            hook(Instrumentation.class,"callActivityOnCreate",GoogleGeoPolicy.IN);
            hook(Instrumentation.class,"callActivityOnNewIntent",GoogleGeoPolicy.IN);
        }
    }
    private static void hook(Class<?> owner,String method,String stage){
        try{
            XposedBridge.hookAllMethods(owner,method,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    try{
                        Context c=p.thisObject instanceof Context?(Context)p.thisObject:
                                p.args.length>0&&p.args[0] instanceof Context?(Context)p.args[0]:null;
                        if(c==null)return;
                        if(!GoogleGeoPolicy.stageAllowed(c.getPackageName(),stage))return;
                        Intent intent=null;
                        for(Object a:p.args)if(a instanceof Intent){intent=(Intent)a;break;}
                        if(intent==null&&"callActivityOnCreate".equals(method)&&c instanceof Activity)intent=((Activity)c).getIntent();
                        observe(c,intent,stage);
                    }catch(Throwable ignored){/* observational only */}
                }
            });
        }catch(Throwable ignored){/* unsupported framework variant; never interrupt navigation */}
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
        StringBuilder text=new StringBuilder("Google geo RC2 只读诊断\n");
        text.append(captureUntil>now?"采集中（剩余 "+((captureUntil-now+999)/1000)+" 秒）":"未采集").append('\n');
        if(events.isEmpty())text.append("暂无记录。请在 LSPosed 勾选两个 Google 应用并重启目标应用；开始诊断后从查找中心跳转地图。\n");
        Event outgoing=null;
        for(Event e:events){
            text.append(e.stage).append(" · ").append(e.format).append('\n');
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
                if(GoogleGeoPolicy.OUT.equals(e.stage))outgoing=e;
                else if(outgoing!=null&&e.time-outgoing.time<=15_000)
                    text.append("  与最近发出坐标：").append(GoogleGeoPolicy.delta(outgoing.point,e.point)).append('\n');
            }else if(GoogleGeoPolicy.OUT.equals(e.stage))outgoing=null;
        }
        text.append("仅观察 geo: 跳转；双向候选是经验近似，参考点须对应同一目标。未确认坐标系或地图 Marker 渲染。");
        return text.toString();
    }
    static void show(Activity activity){
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Google 定位诊断 RC2（只读）")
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
        String[] items={"停止采集并刷新","输入参考坐标（可选）","复制脱敏报告","清除全部记录","刷新","手动地图预览（最近接收坐标）"};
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
            show(activity);
        }).setNegativeButton("返回",(d,w)->show(activity)).show();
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
                            .setMessage("候选仅用于中国大陆坐标问题的人工验证。继续将停止本轮采集，使用普通地图查询打开所选坐标；不会启动导航、修改共享位置或原始 Intent。")
                            .setPositiveButton("打开地图",(confirm,which)->{
                                synchronized(GoogleGeoDiagnostic.class){
                                    expire(SystemClock.elapsedRealtime());
                                    if(session!=generation||retainUntil==0){
                                        Toast.makeText(activity,"诊断记录已失效",Toast.LENGTH_SHORT).show();return;
                                    }
                                    stop();
                                }
                                try{
                                    activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(GoogleGeoPolicy.previewUri(selected))).setPackage(GoogleGeoPolicy.MAPS));
                                }catch(android.content.ActivityNotFoundException|SecurityException ignored){
                                    Toast.makeText(activity,"无法打开 Google Maps",Toast.LENGTH_SHORT).show();
                                }
                            }).setNegativeButton("取消",null).show();
                }).setNegativeButton("返回",(d,w)->show(activity)).show();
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
