package com.jon.timeledger;
import java.time.*;
import java.util.*;
final class TimeMath {
    static final String[] NAMES={"雅思","CS50x","CS146S","闲鱼商业与赚钱","期末复习","兴趣爱好","体育锻炼","跨保科研","智能系统建设","睡眠","日常生活","弹性时间"};
    static final int[] MINUTES={60,60,30,60,60,60,60,90,90,480,120,270};
    record Entry(int cat,long start,long end,String note) {}
    static long overlap(long s,long e,long a,long b){return Math.max(0,Math.min(e,b)-Math.max(s,a));}
    static void validate(Entry e,List<Entry> entries,int ignore,long now){
        if(e.cat()<0||e.cat()>=NAMES.length||e.start()<=0||e.end()<=e.start()||e.end()>now)throw new IllegalArgumentException("活动或起止时间无效");
        for(int i=0;i<entries.size();i++){Entry x=entries.get(i);if(i!=ignore&&overlap(x.start(),x.end(),e.start(),e.end())>0)throw new IllegalArgumentException("与已有记录重叠");}
    }
    static long[] totals(List<Entry> entries,long a,long b){long[] out=new long[NAMES.length];for(Entry e:entries)out[e.cat()]+=overlap(e.start(),e.end(),a,b);return out;}
    static long boundary(LocalDate d,ZoneId z){return d.atStartOfDay(z).toInstant().toEpochMilli();}
    static String duration(long millis){long s=Math.max(0,millis/1000);return String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60);}
}
