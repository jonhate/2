package com.jon.timeledger;
import android.Manifest;import android.app.*;import android.content.*;import android.content.pm.PackageManager;import android.os.*;import android.net.Uri;import android.widget.*;import android.view.*;import java.time.*;import java.time.format.*;import java.util.*;import java.io.*;import java.nio.charset.StandardCharsets;import org.json.*;
public class MainActivity extends Activity {
    LinearLayout col;
    TextView clock, stats;
    Button stop;
    Button[] choices;
    Ledger snapshot;
    boolean details=false;
    int period=0;
    final Handler h=new Handler(Looper.getMainLooper());
    final ZoneId zone=ZoneId.systemDefault();
    final DateTimeFormatter fmt=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);
    final Runnable tick=new Runnable(){public void run(){renderClock();if(details&&stats!=null&&snapshot!=null)renderStats(snapshot);h.postDelayed(this,1000);}};
    final BroadcastReceiver changes=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){updateStats();}};
    @Override public void onCreate(Bundle b){super.onCreate(b);build();}
    @Override protected void onResume(){super.onResume();IntentFilter f=new IntentFilter(TimerService.ACTION);if(Build.VERSION.SDK_INT>=33)registerReceiver(changes,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(changes,f);updateStats();h.removeCallbacks(tick);h.post(tick);}
    @Override protected void onPause(){h.removeCallbacks(tick);unregisterReceiver(changes);super.onPause();}
    @Override public void onBackPressed(){if(details)build();else super.onBackPressed();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void fail(Exception e){new AlertDialog.Builder(this).setTitle("操作失败").setMessage(e.toString()).setPositiveButton("关闭",null).show();}
    void text(String s,int size){TextView t=new TextView(this);t.setTextSize(size);t.setText(s);col.addView(t);}
    Button action(String s,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(15);b.setOnClickListener(v->r.run());return b;}
    void button(String s,Runnable r){col.addView(action(s,r));}
    void page(){ScrollView sc=new ScrollView(this);sc.setFillViewport(true);col=new LinearLayout(this);col.setOrientation(1);col.setPadding(dp(16),dp(12),dp(16),dp(12));sc.addView(col);setContentView(sc);clock=new TextView(this);clock.setTextSize(16);clock.setPadding(0,dp(4),0,dp(6));}
    void build(){
        details=false;stats=null;page();
        text("你正在做什么？",25);col.addView(clock);
        choices=new Button[TimeMath.NAMES.length];
        for(int i=0;i<choices.length;i+=2){
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
            for(int j=i;j<Math.min(i+2,choices.length);j++){
                final int n=j;Button b=action(TimeMath.NAMES[j],()->change(n));
                b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(4),dp(2),dp(4),dp(2));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),0,dp(2),0);row.addView(b,lp);choices[j]=b;
            }
            col.addView(row);
        }
        LinearLayout footer=new LinearLayout(this);footer.setOrientation(LinearLayout.HORIZONTAL);
        stop=action("结束计时",()->change(-1));footer.addView(stop,new LinearLayout.LayoutParams(0,-2,1));
        footer.addView(action("账本 / 设置",this::showDetails),new LinearLayout.LayoutParams(0,-2,1));col.addView(footer);
        updateStats();
    }
    void showDetails(){
        details=true;choices=null;stop=null;page();button("返回活动选择",this::build);text("时间账本",25);col.addView(clock);
        LinearLayout row=new LinearLayout(this);for(String s:new String[]{"今日","本周","本月"}){int i=row.getChildCount();Button b=action(s,()->{period=i;updateStats();});row.addView(b,new LinearLayout.LayoutParams(0,-2,1));}col.addView(row);
        stats=new TextView(this);stats.setTextSize(15);col.addView(stats);
        button("补记时间",()->edit(-1));button("历史记录 / 修改 / 删除",this::history);button("今天的复盘",this::review);
        button("启用锁屏常驻通知",()->{getSharedPreferences("settings",0).edit().putBoolean("notification_enabled",true).apply();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);else refreshService();});
        button("关闭常驻通知（保留计时）",()->{getSharedPreferences("settings",0).edit().putBoolean("notification_enabled",false).apply();stopService(new Intent(this,TimerService.class));});
        button("选择本地数据备份目录",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),10));
        button("导出 JSON",()->createFile("application/json","时间账本.json",11));button("导出 CSV",()->createFile("text/csv","时间流水.csv",12));button("从本地 JSON 恢复",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE),13));
        text("记录保存在本机。可选择空文件夹自动备份。锁屏显示由系统通知设置控制。",13);updateStats();
    }
    void refreshService(){try{TimerService.refresh(this);}catch(Exception e){Toast.makeText(this,"计时已保留，通知启动失败："+e.getMessage(),Toast.LENGTH_LONG).show();}}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)refreshService();}
    void change(int n){try{Ledger l=new Ledger(this);if(l.active!=n){l.switchTo(n,System.currentTimeMillis());warn(l);refreshService();}updateStats();}catch(Exception e){fail(e);}}
    void warn(Ledger l){if(!l.backupError.isEmpty())Toast.makeText(this,l.backupError,Toast.LENGTH_LONG).show();}
    void renderClock(){if(snapshot==null)return;long now=System.currentTimeMillis();clock.setText(snapshot.active<0?"未计时 · 点选活动开始":TimeMath.NAMES[snapshot.active]+" · "+TimeMath.duration(now-snapshot.start));}
    void updateStats(){try{snapshot=new Ledger(this);renderClock();if(choices!=null){for(int i=0;i<choices.length;i++){boolean selected=snapshot.active==i;choices[i].setText((selected?"✓ ":"")+TimeMath.NAMES[i]);choices[i].setSelected(selected);choices[i].setContentDescription(TimeMath.NAMES[i]+(selected?"，正在计时":""));}stop.setEnabled(snapshot.active>=0);}if(details&&stats!=null)renderStats(snapshot);}catch(Exception e){snapshot=null;clock.setText("读取失败："+e.getMessage());}}
    void renderStats(Ledger l){long now=System.currentTimeMillis();LocalDate today=LocalDate.now(zone),a=today,b=today.plusDays(1);if(period==1){a=today.minusDays(today.getDayOfWeek().getValue()-1);b=a.plusDays(7);}else if(period==2){a=today.withDayOfMonth(1);b=a.plusMonths(1);}LocalDate plan=LocalDate.of(2026,12,9);LocalDate budgetStart=a.isBefore(plan)?plan:a;long days=Math.max(0,java.time.temporal.ChronoUnit.DAYS.between(budgetStart,today)+1);long[] totals=TimeMath.totals(l.all(now),TimeMath.boundary(a,zone),TimeMath.boundary(b,zone));StringBuilder s=new StringBuilder("实际 / 截至今天预算\n\n");long total=0;for(int i=0;i<12;i++){total+=totals[i];s.append(TimeMath.NAMES[i]).append("   ").append(String.format(Locale.CHINA,"%.1fh / %.1fh",totals[i]/3600000.0,TimeMath.MINUTES[i]*days/60.0)).append('\n');}s.append("\n已记录 ").append(String.format(Locale.CHINA,"%.2f 小时",total/3600000.0));stats.setText(s);}
    String local(long m){return Instant.ofEpochMilli(m).atZone(zone).format(fmt);}
    long parse(String s){return LocalDateTime.parse(s.trim(),fmt).atZone(zone).toInstant().toEpochMilli();}
    EditText field(LinearLayout box,String hint,String value){EditText e=new EditText(this);e.setHint(hint);e.setText(value);box.addView(e);return e;}
    void edit(int index){try{Ledger initial=new Ledger(this);TimeMath.Entry old=index<0?null:initial.entries.get(index);LinearLayout box=new LinearLayout(this);box.setOrientation(1);Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,TimeMath.NAMES));if(old!=null)spinner.setSelection(old.cat());box.addView(spinner);long now=System.currentTimeMillis();EditText s=field(box,"开始 yyyy-MM-dd HH:mm",local(old==null?now-1800000:old.start()));EditText e=field(box,"结束 yyyy-MM-dd HH:mm",local(old==null?now:old.end()));EditText n=field(box,"备注",old==null?"":old.note());AlertDialog dlg=new AlertDialog.Builder(this).setTitle(index<0?"补记":"修改记录").setView(box).setNegativeButton("取消",null).setPositiveButton("保存",null).create();dlg.setOnShowListener(d->dlg.getButton(-1).setOnClickListener(v->{try{Ledger l=new Ledger(this);if(old!=null&&(index>=l.entries.size()||!old.equals(l.entries.get(index))))throw new IOException("记录已变化，请重新打开");l.put(new TimeMath.Entry(spinner.getSelectedItemPosition(),parse(s.getText().toString()),parse(e.getText().toString()),n.getText().toString()),index);warn(l);dlg.dismiss();updateStats();}catch(Exception ex){fail(ex);}}));dlg.show();}catch(Exception e){fail(e);}}
    void history(){try{Ledger l=new Ledger(this);Integer[] order=new Integer[l.entries.size()];for(int i=0;i<order.length;i++)order[i]=i;Arrays.sort(order,(i,j)->Long.compare(l.entries.get(j).start(),l.entries.get(i).start()));String[] labels=new String[order.length];for(int i=0;i<order.length;i++){TimeMath.Entry e=l.entries.get(order[i]);labels[i]=TimeMath.NAMES[e.cat()]+"  "+local(e.start())+"  "+TimeMath.duration(e.end()-e.start());}new AlertDialog.Builder(this).setTitle("历史记录").setItems(labels,(d,i)->{int index=order[i];new AlertDialog.Builder(this).setItems(new String[]{"修改","删除"},(x,k)->{if(k==0)edit(index);else new AlertDialog.Builder(this).setMessage("确定删除这条记录？").setNegativeButton("取消",null).setPositiveButton("删除",(y,z)->{try{Ledger current=new Ledger(this);if(index>=current.entries.size()||!l.entries.get(index).equals(current.entries.get(index)))throw new IOException("记录已变化");current.entries.remove(index);current.save();warn(current);updateStats();}catch(Exception ex){fail(ex);}}).show();}).show();}).setPositiveButton("关闭",null).show();}catch(Exception e){fail(e);}}
    void review(){try{String day=LocalDate.now(zone).toString();Ledger l=new Ledger(this);EditText e=new EditText(this);e.setText(l.reviews.optString(day));new AlertDialog.Builder(this).setTitle("今天的偏差与改进").setView(e).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{try{Ledger cur=new Ledger(this);cur.reviews.put(day,e.getText().toString());cur.save();warn(cur);}catch(Exception ex){fail(ex);}}).show();}catch(Exception e){fail(e);}}
    void createFile(String type,String name,int code){startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name),code);}
    String csv(String s){return "\""+s.replaceAll("^[=+@\\-\\t\\r]","'$0").replace("\"","\"\"")+"\"";}
    byte[] csvData(Ledger l){StringBuilder b=new StringBuilder("\uFEFF活动,开始,结束,分钟,备注\n");for(TimeMath.Entry e:l.all(System.currentTimeMillis()))b.append(csv(TimeMath.NAMES[e.cat()])).append(',').append(csv(local(e.start()))).append(',').append(csv(local(e.end()))).append(',').append((e.end()-e.start())/60000.0).append(',').append(csv(e.note())).append('\n');return b.toString().getBytes(StandardCharsets.UTF_8);}
    @Override protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();try{if(code==10){getContentResolver().takePersistableUriPermission(uri,data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));getSharedPreferences("settings",0).edit().putString("folder",uri.toString()).apply();Ledger l=new Ledger(this);l.save();warn(l);if(l.backupError.isEmpty())Toast.makeText(this,"本地副本已保存",Toast.LENGTH_SHORT).show();}else if(code==11||code==12){Ledger l=new Ledger(this);try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("不能写入文件");out.write(code==11?l.bytes():csvData(l));}}else if(code==13){final JSONObject j;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("无法打开文件");j=new JSONObject(new String(Ledger.read(in),StandardCharsets.UTF_8));}new AlertDialog.Builder(this).setMessage("恢复会替换现有记录，请先导出备份。确定？").setNegativeButton("取消",null).setPositiveButton("恢复",(d,w)->{try{Ledger l=new Ledger(this);l.load(j);l.save();warn(l);refreshService();updateStats();}catch(Exception ex){fail(ex);}}).show();}}catch(Exception e){fail(e);}}
}
