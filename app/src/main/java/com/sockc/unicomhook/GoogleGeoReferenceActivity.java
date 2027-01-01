package com.sockc.unicomhook;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Explicit foreground own-device sampling only. No service, persistent coordinates or background permission. */
public final class GoogleGeoReferenceActivity extends Activity {
    private static final int PERMISSION=4201;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final List<GoogleGeoReferencePolicy.Fix> fixes=new ArrayList<>();
    private LocationManager manager;
    private TextView status;
    private Button start;
    private boolean sampling;
    private long started, session;
    private int rejected;
    private final Runnable timeout=()->finishSample(true);
    private final LocationListener listener=new LocationListener(){
        @Override public void onLocationChanged(Location l){
            if(!sampling||l==null)return;
            long now=SystemClock.elapsedRealtime();
            GoogleGeoReferencePolicy.Fix f=GoogleGeoReferencePolicy.accept(
                    GoogleGeoPolicy.point(l.getLatitude(),l.getLongitude()),l.getElapsedRealtimeNanos()/1_000_000L,
                    now,started,l.hasAccuracy()?l.getAccuracy():Double.NaN,
                    Build.VERSION.SDK_INT>=31?l.isMock():l.isFromMockProvider(),LocationManager.GPS_PROVIDER.equals(l.getProvider()));
            if(f==null||(!fixes.isEmpty()&&f.time<=fixes.get(fixes.size()-1).time)){rejected++;refresh();return;}
            if(fixes.size()<GoogleGeoReferencePolicy.MAX_COUNT)fixes.add(f);
            refresh();
        }
        @Override public void onProviderDisabled(String p){if(sampling){finishSample(false);status.setText("GPS 已关闭，未保存本次采样。");}}
        @Override public void onProviderEnabled(String p){}
        @Override public void onStatusChanged(String p,int s,Bundle b){}
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*getResources().getDisplayMetrics().density);body.setPadding(pad,pad,pad,pad);
        TextView heading=new TextView(this);heading.setText("实时 GPS 参考采样");heading.setTextSize(24);body.addView(heading);
        TextView help=new TextView(this);help.setText("只测试本机设备。请保持静止，在跳转前和返回后各采一次。每次最多30秒，仅在本页前台采集。不需要后台定位，不上传。采用 GPS_PROVIDER 的位置坐标（WGS-84 假设，非地图坐标）。");body.addView(help);
        status=new TextView(this);status.setText("等待开始。");status.setTextSize(16);body.addView(status);
        start=new Button(this);start.setText("开始 30 秒采样");start.setOnClickListener(v->request());body.addView(start);
        Button finish=new Button(this);finish.setText("结束并保存合格采样");finish.setOnClickListener(v->{if(sampling)finishSample(true);});body.addView(finish);
        Button back=new Button(this);back.setText("返回诊断");back.setOnClickListener(v->{finishSample(false);finish();});body.addView(back);
        setContentView(body);
    }
    private void request(){
        if(sampling)return;
        if(GoogleGeoDiagnostic.referenceSession()==0){status.setText("请先开启 Google 定位诊断会话。");return;}
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},PERMISSION);
        }else begin();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code!=PERMISSION)return;
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            status.setText("需允许精确位置（仅使用期间）。未采集。");return;
        }
        status.setText("权限已授权，请点击开始采样。");
    }
    private void begin(){
        session=GoogleGeoDiagnostic.referenceSession();
        if(session==0){status.setText("诊断会话已失效，请重新开始。");return;}
        manager=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(manager==null||!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)){status.setText("GPS 未启用或不可用。");return;}
        fixes.clear();rejected=0;started=SystemClock.elapsedRealtime();sampling=true;start.setEnabled(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try{manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,listener,Looper.getMainLooper());
            handler.postDelayed(timeout,GoogleGeoReferencePolicy.WINDOW_MS);refresh();
        }catch(RuntimeException e){finishSample(false);status.setText("无法开始 GPS 采样，请检查权限和定位开关。");}
    }
    private void refresh(){
        status.setText("采集中：有效 "+fixes.size()+" 点；拒绝 "+rejected+" 点。\n请保持静止；拒绝模拟、过期、精度半径大于30米的定位点。");
    }
    private void finishSample(boolean save){
        if(!sampling)return;
        sampling=false;handler.removeCallbacks(timeout);
        if(manager!=null)try{manager.removeUpdates(listener);}catch(RuntimeException ignored){}
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);start.setEnabled(true);
        GoogleGeoReferencePolicy.Sample s=save?GoogleGeoReferencePolicy.summarize(fixes):null;
        fixes.clear();
        if(!save){status.setText("采样已取消，未保存。");return;}
        if(s==null){status.setText("有效样本不足、时间跨度不足或位置波动过大；请静止后重试。");return;}
        if(!GoogleGeoDiagnostic.addReferenceSample(session,s)){status.setText("会话失效，未保存。");return;}
        status.setText("本机 GPS 参考已加入诊断：\n"+GoogleGeoReferencePolicy.quality(s)+"\n可返回诊断并继续测试。");
    }
    @Override protected void onPause(){finishSample(false);super.onPause();}
    @Override protected void onDestroy(){finishSample(false);handler.removeCallbacks(timeout);super.onDestroy();}
}
