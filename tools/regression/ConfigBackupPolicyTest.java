package com.sockc.unicomhook;
import java.util.*;
import java.nio.charset.StandardCharsets;
public final class ConfigBackupPolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static void reject(Runnable r,String msg){boolean failed=false;try{r.run();}catch(IllegalArgumentException ex){failed=true;}check(failed,msg);}
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    public static void main(String[] args){
        String cap=FeatureRegistry.UNIVERSAL_AD_BANNER,pkg="com.example.app",other="com.example.other";
        String key=FeatureRegistry.universalAppKey(cap,pkg),foreign=FeatureRegistry.universalAppKey(cap,other);
        Map<String,Object> vals=new HashMap<>();
        vals.put(key,true);vals.put(foreign,false);vals.put(FeatureRegistry.UNIVERSAL_TOOLS,false);
        vals.put("_last_changed_at",123L);vals.put("_universal_app_scope_migrated_v1",true);vals.put("unknown",true);vals.put("sms_sender.note","private");
        Map<String,Boolean> snapshot=ConfigBackupPolicy.snapshot(vals);
        check(snapshot.get(key)&&!snapshot.get(foreign),"both explicit selections");
        check(!snapshot.get(FeatureRegistry.UNIVERSAL_TOOLS),"global false");
        check(snapshot.keySet().containsAll(FeatureRegistry.allPreferenceKeys()),"all registered feature defaults");
        check(!snapshot.containsKey("_last_changed_at")&&!snapshot.containsKey("_universal_app_scope_migrated_v1"),"no internal state");
        check(!snapshot.containsKey("unknown")&&!snapshot.containsKey("sms_sender.note"),"no unknown or private content");
        byte[] encoded=ConfigBackupPolicy.encode(snapshot);
        check(ConfigBackupPolicy.decode(encoded).equals(snapshot),"round trip");
        check(Arrays.equals(encoded,ConfigBackupPolicy.encode(new HashMap<>(snapshot))),"deterministic encoding");
        check(ConfigBackupPolicy.decode(bytes(new String(encoded,StandardCharsets.UTF_8).replace("\n","\r\n"))).equals(snapshot),"CRLF");
        Map<String,Object> current=new HashMap<>(vals);current.put(key,false);current.put(foreign,true);
        String retained=FeatureRegistry.universalAppKey(cap,"com.example.retained");current.put(retained,true);
        Map<String,Boolean> changes=ConfigBackupPolicy.changes(current,snapshot);
        check(changes.size()==2&&changes.get(key)&&!changes.get(foreign),"merge delta");
        check(!changes.containsKey(retained),"missing app preserved");
        check(ConfigBackupPolicy.affectedPackages(changes).equals(new TreeSet<>(Arrays.asList(pkg,other))),"affected packages");
        check(ConfigBackupPolicy.globalChanges(changes)==0,"no global change");
        current.putAll(changes);
        check(ConfigBackupPolicy.changes(current,snapshot).isEmpty(),"idempotent restore");
        check(Boolean.TRUE.equals(current.get(retained))&&current.get("_last_changed_at").equals(123L),"unrelated state preserved");
        String prefix=ConfigBackupPolicy.HEADER+"\n";
        reject(()->ConfigBackupPolicy.decode(bytes("S-Tool-Config/2\n"+key+"=1\n")),"unknown schema");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+key+"=1\n"+key+"=0\n")),"duplicate");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+key+"=true\n")),"not binary");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+"unknown=1\n")),"unknown key");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+"_last_changed_at=1\n")),"internal key");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+FeatureRegistry.universalAppKey(cap,"com.android.settings")+"=1\n")),"protected package");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+FeatureRegistry.universalAppKey(cap,"not a package")+"=1\n")),"invalid package");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix+key+"=1\n\n"+foreign+"=0\n")),"embedded empty line");
        reject(()->ConfigBackupPolicy.decode(bytes(prefix)),"empty config");
        reject(()->ConfigBackupPolicy.decode(new byte[]{(byte)0xc3,0x28}),"invalid UTF-8");
        reject(()->ConfigBackupPolicy.decode(new byte[ConfigBackupPolicy.MAX_BYTES+1]),"oversize");
        reject(()->ConfigBackupPolicy.encode(Collections.singletonMap(key,null)),"null value");
        Map<String,Boolean> many=new HashMap<>();for(int i=0;i<=ConfigBackupPolicy.MAX_KEYS;i++)many.put(FeatureRegistry.universalAppKey(cap,"com.example.app"+i),true);
        reject(()->ConfigBackupPolicy.encode(many),"too many keys");
        Map<String,Boolean> global=ConfigBackupPolicy.changes(current,Collections.singletonMap(FeatureRegistry.UNIVERSAL_TOOLS,true));
        check(ConfigBackupPolicy.globalChanges(global)==1,"global preview");
        System.out.println("PASS "+n+" config backup policy cases");
    }
}
