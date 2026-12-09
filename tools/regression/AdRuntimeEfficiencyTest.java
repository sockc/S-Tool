package com.sockc.unicomhook;
import java.util.*;

public final class AdRuntimeEfficiencyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static final AdEventBatch.Validator ALLOW=(f,e)->"sdk.admob".equals(f)&&Arrays.asList("detected","installed","late_detected").contains(e);
    public static void main(String[] args){
        Map<String,Integer> pending=new LinkedHashMap<>();
        AdEventBatch.add(pending,"sdk.admob","detected",1);
        AdEventBatch.add(pending,"sdk.admob","installed",2);
        AdEventBatch.add(pending,"sdk.admob","detected",3);
        List<AdEventBatch.Row> rows=AdEventBatch.chunks(pending).get(0);
        check(rows.size()==2,"coalescing");
        check(rows.get(0).event.equals("installed")&&rows.get(1).count==4,"last observed ordering");
        check(AdEventBatch.valid(rows,ALLOW),"valid batch");
        check(!AdEventBatch.valid(Collections.emptyList(),ALLOW),"empty rejected");
        check(!AdEventBatch.valid(null,ALLOW),"null rejected");
        check(!AdEventBatch.valid(Arrays.asList(rows.get(0),rows.get(0)),ALLOW),"duplicate rejected");
        check(!AdEventBatch.valid(Arrays.asList(rows.get(0),new AdEventBatch.Row("bad","installed",1)),ALLOW),"whole batch invalid");
        check(!AdEventBatch.valid(Arrays.asList(new AdEventBatch.Row("sdk.admob","detected",0)),ALLOW),"zero");
        check(!AdEventBatch.valid(Arrays.asList(new AdEventBatch.Row("sdk.admob","detected",10001)),ALLOW),"count cap");
        check(AdEventBatch.valid(Arrays.asList(new AdEventBatch.Row("sdk.admob","late_detected",1)),ALLOW),"late event allowed");
        AdEventBatch.add(pending,"sdk.admob","detected",Integer.MAX_VALUE);
        check(pending.get("sdk.admob|detected")==10000,"overflow capped");
        for(int i=0;i<300;i++)AdEventBatch.add(pending,"feature"+i,"event",1);
        check(pending.size()==256,"pending bounded");
        AdEventBatch.add(pending,"sdk.admob","installed",3);
        check(pending.get("sdk.admob|installed")==5,"existing accepted at limit");
        List<List<AdEventBatch.Row>> chunks=AdEventBatch.chunks(pending);
        check(chunks.size()==8,"8 batches");
        check(chunks.stream().allMatch(c->c.size()==32),"chunk sizes");
        check(AdEventBatch.sum(Integer.MAX_VALUE,10000)==Integer.MAX_VALUE,"storage saturation");
        check(AdEventBatch.sum(4,5)==9,"normal sum");
        AdLateProbePolicy probe=new AdLateProbePolicy(100);
        check(probe.mark("admob")&&probe.seen("admob"),"initial SDK");
        check(!probe.mark("admob")&&!probe.mark("unknown"),"dedup and catalog");
        check(!probe.due(99)&&!probe.due(10099),"early/clock reversal");
        check(probe.due(10100)&&probe.attempts()==1,"first spaced probe");
        check(!probe.due(10101),"throttle");
        check(probe.mark("max")&&probe.seen("max"),"new SDK");
        check(probe.due(20100)&&probe.due(30100),"next probes");
        check(!probe.due(9999999)&&probe.attempts()==3,"bounded lifetime");
        String pkg="com.example.a",key=pkg+".sdk.max.late_detected";
        Map<String,Object> prefs=new HashMap<>();prefs.put(key,1);prefs.put(key+".day",2026344);
        AdStatsSnapshot snapshot=new AdStatsSnapshot(prefs,2026344);
        check(snapshot.packages().contains(pkg),"late package visible");
        check(snapshot.sdkSummary(pkg,"max").contains("延迟检测"),"late diagnostic");
        check(new AdStatsSnapshot(prefs,2026345).packages().isEmpty(),"no stale late event");
        System.out.println("PASS "+n+" ad runtime efficiency cases");
    }
}
