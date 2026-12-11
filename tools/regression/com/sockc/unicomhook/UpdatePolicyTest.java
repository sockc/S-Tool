package com.sockc.unicomhook;

public final class UpdatePolicyTest {
    private static int count;
    private static void check(boolean condition){
        if(!condition)throw new AssertionError("Update policy case "+(count+1));
        count++;
    }
    private static void reject(Runnable r){
        try{r.run();throw new AssertionError("Expected invalid version rejection");}
        catch(IllegalArgumentException expected){count++;}
    }
    public static void main(String[] args){
        check(UpdatePolicy.hasUpdate("1.7.1","v1.8.0"));
        check(!UpdatePolicy.hasUpdate("1.8.0","v1.8.0"));
        check(!UpdatePolicy.hasUpdate("1.8.1","v1.8.0"));
        check(UpdatePolicy.hasUpdate("1.9.9","v1.10.0"));
        check(UpdatePolicy.hasUpdate("1.99.99","v2.0.0"));
        check(UpdatePolicy.hasUpdate("1.8.9","v1.8.10"));
        check(UpdatePolicy.compare("1.8.0","1.8.1")<0);
        check(UpdatePolicy.compare("1.8.0","1.8.0")==0);
        reject(()->UpdatePolicy.stableVersion("v1.8.0-rc1"));
        reject(()->UpdatePolicy.stableVersion("v1.8.0-beta"));
        reject(()->UpdatePolicy.stableVersion("1.8.0"));
        reject(()->UpdatePolicy.stableVersion("v01.8.0"));
        reject(()->UpdatePolicy.stableVersion("v1.8"));
        reject(()->UpdatePolicy.stableVersion("v1.8.9999999999"));
        reject(()->UpdatePolicy.stableVersion("v1.8.0/../"));
        reject(()->UpdatePolicy.stableVersion(null));
        reject(()->UpdatePolicy.compare("版本未知","1.8.0"));
        String tag="v1.8.0";
        String apk=UpdatePolicy.RELEASES+"/download/"+tag+"/app-release.apk";
        check(UpdatePolicy.officialApk(tag,"app-release.apk",apk));
        check(!UpdatePolicy.officialApk(tag,"app-debug.apk",apk));
        check(!UpdatePolicy.officialApk(tag,"app-release.apk",apk+"?other=1"));
        check(!UpdatePolicy.officialApk(tag,"app-release.apk",apk.replace("https:","http:")));
        check(!UpdatePolicy.officialApk(tag,"app-release.apk",apk.replace("github.com","evil.example")));
        check(!UpdatePolicy.officialApk(tag,"app-release.apk",apk.replace("sockc/S-Tool","other/S-Tool")));
        check(!UpdatePolicy.officialApk(tag,"app-release.apk",apk.replace(tag,"v1.7.1")));
        check(UpdatePolicy.releasePage(tag).equals(UpdatePolicy.RELEASES+"/tag/"+tag));
        System.out.println("PASS "+count+" update policy cases");
    }
}
