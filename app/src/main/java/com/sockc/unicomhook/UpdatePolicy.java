package com.sockc.unicomhook;

/** Pure release identity and version decisions, independent of Android/network. */
final class UpdatePolicy {
    static final String RELEASES="https://github.com/sockc/S-Tool/releases";
    static final String API="https://api.github.com/repos/sockc/S-Tool/releases/latest";
    private UpdatePolicy(){}
    private static int[] version(String raw){
        if(raw==null||!raw.matches("(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})"))
            throw new IllegalArgumentException("Invalid stable version");
        String[] parts=raw.split("\\.");
        return new int[]{Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),Integer.parseInt(parts[2])};
    }
    static String stableVersion(String tag){
        if(tag==null||!tag.startsWith("v"))throw new IllegalArgumentException("Invalid release tag");
        String name=tag.substring(1);version(name);return name;
    }
    static int compare(String left,String right){
        int[] a=version(left),b=version(right);
        for(int i=0;i<3;i++){int order=Integer.compare(a[i],b[i]);if(order!=0)return order;}
        return 0;
    }
    static boolean hasUpdate(String installed,String tag){return compare(stableVersion(tag),installed)>0;}
    static String releasePage(String tag){stableVersion(tag);return RELEASES+"/tag/"+tag;}
    static boolean officialApk(String tag,String name,String url){
        stableVersion(tag);
        return "app-release.apk".equals(name)&&
                (RELEASES+"/download/"+tag+"/app-release.apk").equals(url);
    }
}
