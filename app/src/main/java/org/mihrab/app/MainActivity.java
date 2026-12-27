package org.mihrab.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private final ArrayList<Passage> passages = new ArrayList<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    private LinearLayout root, body, results, nav;
    private ScrollView scroll;
    private int paper, ink, muted, accent, line, wash;
    private boolean dark, reader;
    private int page=0, groupSurah=0, range=0, fontSize=28, featured=41, generation=0;
    private String groupTopic="", query="";
    private Passage current;
    private final HashMap<Integer,Integer> charsCache=new HashMap<>();
    private JSONArray surahCache;
    private JSONArray pageCache;
    private static final double CHARS_PER_SECOND=5.0;
    private static final String DATA_SOURCE="https://github.com/gaitco/quran-database/blob/main/data/rukus.json";
    private static final String META_SOURCE="https://api-docs.quran.foundation/docs/content_apis_versioned/4.0.0/list-rukus/";
    private static class Passage {
        int id,s,a,b; String surah,title,topic; JSONArray local;
        Passage(JSONObject j) throws JSONException { id=j.getInt("id");s=j.getInt("surah");a=j.getInt("start");b=j.getInt("end");surah=j.getString("surahName");title=j.getString("title");topic=j.getString("topic");local=j.optJSONArray("localText");if(local==null)local=new JSONArray(); }
        int count(){return b-a+1;}
    }
    @Override public void onCreate(Bundle saved){super.onCreate(saved);try(InputStream in=getAssets().open("passages.json")){JSONArray a=new JSONArray(read(in));for(int i=0;i<a.length();i++)passages.add(new Passage(a.getJSONObject(i)));}catch(Exception e){new AlertDialog.Builder(this).setMessage("تعذر فتح بيانات المقاطع.").setPositiveButton("إغلاق",(d,w)->finish()).show();return;}dark=(getResources().getConfiguration().uiMode & 0x30)==0x20;render();}
    private static String read(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private static String ar(int n){String s=Integer.toString(n);StringBuilder b=new StringBuilder();for(char c:s.toCharArray())b.append((char)('٠'+c-'0'));return b.toString();}
    private static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFKD).replaceAll("[\\p{M}ـ]","").replace('ٱ','ا').replace('ى','ي').replace('ة','ه').trim().toLowerCase(Locale.ROOT);}
    private void colors(){paper=Color.parseColor(dark?"#1C2421":"#F8F6F0");ink=Color.parseColor(dark?"#EBECE2":"#252824");muted=Color.parseColor(dark?"#A8B0A5":"#64685F");accent=Color.parseColor(dark?"#B7D5C6":"#254B45");line=Color.parseColor(dark?"#3B4942":"#D9D8CD");wash=Color.parseColor(dark?"#2B3B33":"#E9EEE8");getWindow().setStatusBarColor(paper);getWindow().setNavigationBarColor(paper);getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|(android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));}
    private LinearLayout vertical(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);x.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);return x;}
    private LinearLayout horizontal(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.HORIZONTAL);x.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
    private TextView text(String s,int size,int c,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(c);t.setGravity(Gravity.START);t.setTextDirection(View.TEXT_DIRECTION_RTL);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));t.setLineSpacing(dp(3),1.1f);return t;}
    private void add(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void space(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private void divider(LinearLayout l){View v=new View(this);v.setBackgroundColor(line);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView action(String s,Runnable r){TextView t=text(s,14,accent,true);t.setPadding(dp(9),dp(12),dp(9),dp(12));t.setMinHeight(dp(48));t.setGravity(Gravity.CENTER);t.setOnClickListener(v->r.run());t.setFocusable(true);return t;}
    private void heading(LinearLayout l,String h,String sub){space(l,16);add(l,text(h,30,ink,true));space(l,6);add(l,text(sub,14,muted,false));space(l,18);}
    private void render(){generation++;reader=false;results=null;colors();root=vertical();root.setBackgroundColor(paper);setContentView(root);LinearLayout header=horizontal();header.setPadding(dp(20),dp(8),dp(12),dp(8));weight(header,text("مِحراب",25,accent,true));header.addView(action(dark?"فاتح":"ليلي",()->{dark=!dark;render();}));header.addView(action("المصادر",this::about));add(root,header);divider(root);scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=vertical();body.setPadding(dp(22),dp(8),dp(22),dp(28));scroll.addView(body);divider(root);nav=horizontal();String[] tabs={"استكشف","السور","الموضوعات"};for(int i=0;i<3;i++){final int p=i;TextView v=action(tabs[i],()->{page=p;groupSurah=0;groupTopic="";query="";range=0;render();});v.setTextColor(page==i?accent:muted);if(page==i)v.setBackground(bg(wash,0));weight(nav,v);}add(root,nav);if(page==0)discover();else if(groupSurah!=0||!groupTopic.isEmpty())group();else groups();}
    private void notice(LinearLayout l){TextView n=text("فهرس تجريبي لحدود منشورة؛ لم تُوثّق مراجعتها الخاصة بالقراءة في الصلاة.",12,muted,false);n.setPadding(0,dp(8),0,dp(8));n.setOnClickListener(v->about());add(l,n);divider(l);}
    private void discover(){heading(body,"ماذا أقرأ في صلاتي؟","تصفّح مقاطع من القرآن، وتعرّف إلى حدودها ومعانيها.");notice(body);filters();results=vertical();add(body,results);updateResults();}
    private void filters(){space(body,12);EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("ابحث عن سورة أو موضوع أو مرجع مثل ٢:٢٥٥");search.setText(query);search.setTextDirection(View.TEXT_DIRECTION_RTL);search.setPadding(dp(12),dp(8),dp(12),dp(8));search.setBackground(bg(wash,6));add(body,search);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();if(results!=null)updateResults();}public void afterTextChanged(Editable e){}});space(body,10);LinearLayout row=horizontal();weight(row,text("طول التلاوة التقديري",13,muted,false));Spinner spinner=new Spinner(this);String[] labels={"الكل","قصير (أقل من دقيقة)","متوسط (١–٣ دقائق)","طويل (أكثر من ٣ دقائق)"};ArrayAdapter<String> ad=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels){@Override public View getView(int p,View v,ViewGroup parent){TextView t=text(getItem(p),14,ink,true);t.setPadding(dp(8),dp(8),dp(8),dp(8));return t;}@Override public View getDropDownView(int p,View v,ViewGroup parent){TextView t=text(getItem(p),15,ink,false);t.setBackgroundColor(paper);t.setPadding(dp(16),dp(14),dp(16),dp(14));return t;}};spinner.setAdapter(ad);spinner.setSelection(range);spinner.setPopupBackgroundDrawable(bg(paper,5));spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){range=p;if(results!=null)updateResults();}public void onNothingSelected(AdapterView<?> a){}});row.addView(spinner);add(body,row);add(body,text("الطول مقدّر من نص المقطع نفسه بمعدل ٣٠٠ حرف في الدقيقة، لا من عدد الآيات.",11,muted,false));space(body,10);}
    private boolean matches(Passage p){int[] ref=reference(query);if(ref!=null)return p.s==ref[0]&&ref[1]>=p.a&&ref[1]<=p.b;int sec=seconds(p);return (groupSurah==0||p.s==groupSurah)&&(groupTopic.isEmpty()||groupTopic.equals(p.topic))&&(range==0||range==1&&sec<=60||range==2&&sec>60&&sec<=180||range==3&&sec>180)&&norm(p.surah+" "+p.title+" "+p.topic).contains(norm(query));}
    private void updateResults(){results.removeAllViews();ArrayList<Passage> items=new ArrayList<>();for(Passage p:passages)if(matches(p))items.add(p);if(page==0&&query.isEmpty()&&range==0&&!items.isEmpty()){LinearLayout h=horizontal();weight(h,text("اكتشف مقطعًا",19,ink,true));h.addView(action("مقطع آخر",()->{ArrayList<Passage> other=new ArrayList<>(items);other.removeIf(p->p.id==featured);if(!other.isEmpty())featured=other.get(random.nextInt(other.size())).id;updateResults();}));add(results,h);Passage p=items.get(0);for(Passage x:items)if(x.id==featured)p=x;LinearLayout box=vertical();box.setBackground(bg(wash,4));box.setPadding(dp(15),dp(14),dp(15),dp(14));add(box,text(p.surah+" · "+ar(p.a)+"–"+ar(p.b),13,accent,false));add(box,text(p.title,22,ink,true));add(box,text("عرض المقطع ومصدر حدوده  ←",13,accent,false));final Passage chosen=p;box.setOnClickListener(v->showPassage(chosen));box.setFocusable(true);add(results,box);space(results,20);}add(results,text(ar(items.size())+" مقطعًا",13,muted,false));space(results,8);divider(results);if(items.isEmpty()){int[] rf=reference(query);add(results,text(rf!=null?"لا يوجد مقطع موثق يحتوي هذه الآية.":"لا توجد نتائج مطابقة.",15,muted,false));}for(Passage p:items)passageRow(results,p);}
    private void passageRow(LinearLayout l,Passage p){LinearLayout r=horizontal();r.setPadding(0,dp(13),0,dp(13));LinearLayout v=vertical();add(v,text(p.title,17,ink,true));add(v,text("سورة "+p.surah+" · "+ar(p.a)+"–"+ar(p.b)+" · "+ar(p.count())+" آيات",12,muted,false));weight(r,v);r.addView(text("‹",25,muted,false));r.setOnClickListener(x->showPassage(p));r.setFocusable(true);add(l,r);divider(l);}
    private void groups(){heading(body,page==1?"السور":"الموضوعات",page==1?"كل السور، وما وُثّق من مقاطع فيها.":"تصنيف تحريري أولي للمعاني، لا تصنيف من مصدر خارجي.");notice(body);if(page==1){try{JSONArray all=allSurahs();for(int i=0;i<all.length();i++){JSONObject o=all.getJSONObject(i);final int su=o.getInt("n");final String nm=o.getString("name");final int ay=o.getInt("ayahs");int n=0;for(Passage p:passages)if(p.s==su)n++;final int fn=n;LinearLayout row=horizontal();row.setPadding(0,dp(12),0,dp(12));LinearLayout v=vertical();add(v,text(nm,17,ink,true));add(v,text(ar(ay)+" آية",12,muted,false));weight(row,v);row.addView(text(fn>0?ar(fn)+" مقاطع  ‹":"لا مقاطع موثقة",13,muted,false));row.setOnClickListener(x->{if(fn>0){groupSurah=su;query="";range=0;render();}else gapDialog(nm,ay);});row.setFocusable(true);add(body,row);divider(body);}}catch(Exception e){add(body,text("تعذّر قراءة فهرس السور.",15,muted,false));}}else{TreeMap<String,Integer> topics=new TreeMap<>();for(Passage p:passages)topics.put(p.topic,topics.getOrDefault(p.topic,0)+1);for(Map.Entry<String,Integer> e:topics.entrySet())groupRow(e.getKey(),e.getValue(),()->{groupTopic=e.getKey();query="";range=0;render();});}}
    private void groupRow(String title,int n,Runnable open){LinearLayout row=horizontal();row.setPadding(0,dp(14),0,dp(14));weight(row,text(title,18,ink,true));row.addView(text(ar(n)+" مقاطع  ‹",13,muted,false));row.setOnClickListener(v->open.run());row.setFocusable(true);add(body,row);divider(body);}
    private void group(){add(body,action(page==1?"العودة إلى السور":"العودة إلى الموضوعات",()->{groupSurah=0;groupTopic="";query="";range=0;render();}));String name=groupTopic;for(Passage p:passages)if(p.s==groupSurah){name="سورة "+p.surah;break;}heading(body,name,"المقاطع المتاحة");notice(body);filters();results=vertical();add(body,results);updateResults();}
    private void showPassage(Passage p){current=p;reader=true;int token=++generation;colors();root=vertical();root.setBackgroundColor(paper);setContentView(root);LinearLayout header=horizontal();header.setPadding(dp(12),dp(5),dp(12),dp(5));weight(header,action("→ العودة إلى الفهرس",this::render));header.addView(action(dark?"فاتح":"ليلي",()->{dark=!dark;showPassage(p);}));add(root,header);divider(root);ScrollView sc=new ScrollView(this);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));LinearLayout l=vertical();l.setPadding(dp(22),dp(8),dp(22),dp(28));sc.addView(l);heading(l,p.title,"سورة "+p.surah+" · الآيات "+ar(p.a)+"–"+ar(p.b));divider(l);LinearLayout tools=horizontal();weight(tools,text(ar(p.count())+" آيات · نحو "+clock(seconds(p))+" دقيقة",13,muted,false));TextView q=text("",fontSize,ink,false);q.setTypeface(Typeface.create("serif",Typeface.NORMAL));q.setGravity(Gravity.CENTER);q.setLineSpacing(dp(8),1.65f);tools.addView(action("أ−",()->{fontSize=Math.max(20,fontSize-2);q.setTextSize(fontSize);}));tools.addView(action("أ+",()->{fontSize=Math.min(44,fontSize+2);q.setTextSize(fontSize);}));add(l,tools);space(l,14);add(l,q);TextView status=text("",12,muted,false);space(l,12);add(l,status);JSONObject pg=pageOf(p.s,p.a);
        if(pg!=null){final int pageNumber=pg.optInt("page",0);add(l,action("صفحة المصحف "+ar(pageNumber)+"  ←",()->showMushafPage(pageNumber)));}
        add(l,action("فتح النص والتفسير في Quran.com ↗",()->open("https://quran.com/"+p.s+"/"+p.a+"-"+p.b)));divider(l);space(l,16);add(l,text("مصدر المقطع وحدوده",18,ink,true));add(l,text("الركوع رقم "+ar(p.id)+" وفق بيانات الركوعات المنشورة. حالة المراجعة: لم تُوثّق مراجعة علمية لهذا النطاق بوصفه مقطعًا للصلاة، ولا يُقدَّم على أنه معتمد. العنوان وصف تحريري أولي. الطول تقدير من نص المقطع.",14,muted,false));add(l,action("بيانات حدود الركوعات ↗",()->open(DATA_SOURCE)));add(l,action("توثيق Quran Foundation ↗",()->open(META_SOURCE)));q.setTextSize(15);
        q.setText("جارٍ فتح النص…");
        io.submit(()->{try{ArrayList<String> a=fetch(p);runOnUiThread(()->{if(generation!=token||isFinishing())return;q.setTextSize(fontSize);display(q,a,p);status.setText("النص من النسخة المضمّنة في التطبيق · رسم عثماني · رواية حفص.");});}catch(Exception e){runOnUiThread(()->{if(generation!=token||isFinishing())return;q.setTextSize(15);q.setText("تعذّر فتح النص المضمّن في هذا الإصدار.");status.setText("");});}});
    }
    private int chars(Passage p){Integer c=charsCache.get(p.id);if(c!=null)return c;int n=0;try{String[] all=QuranText.surah(this,p.s);for(int a=p.a;a<=p.b;a++)n+=norm(all[a-1]).replaceAll("[\\s\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]","").length();}catch(Exception e){n=p.count()*80;}charsCache.put(p.id,n);return n;}
    private int seconds(Passage p){return Math.max(5,Math.round(chars(p)/(float)CHARS_PER_SECOND));}
    private static String clock(int t){return ar(t/60)+":"+(t%60<10?"٠":"")+ar(t%60);}
    private static String digits(String s){StringBuilder b=new StringBuilder();for(char c:s.toCharArray()){if(c>='٠'&&c<='٩')b.append((char)('0'+c-'٠'));else if(c>='0'&&c<='9')b.append(c);}return b.toString();}
    private static int[] reference(String q){String t=digits(norm(q)).replace(" ","");int i=t.indexOf(':');if(i<1)return null;try{int su=Integer.parseInt(t.substring(0,i)),ay=Integer.parseInt(t.substring(i+1));if(su<1||su>114||ay<1||ay>286)return null;return new int[]{su,ay};}catch(Exception e){return null;}}
    private JSONArray allPages()throws Exception{if(pageCache==null){try(InputStream in=getAssets().open("pages.json")){pageCache=new JSONArray(read(in));}}return pageCache;}
    private JSONObject pageOf(int surah,int ayah){try{JSONArray all=allPages();for(int i=0;i<all.length();i++){JSONObject o=all.getJSONObject(i);JSONArray rs=o.getJSONArray("ranges");for(int j=0;j<rs.length();j++){JSONObject r=rs.getJSONObject(j);if(r.getInt("surah")==surah&&ayah>=r.getInt("start")&&ayah<=r.getInt("end"))return o;}}}catch(Exception e){}return null;}
    private JSONArray allSurahs()throws Exception{if(surahCache==null){try(InputStream in=getAssets().open("surahs.json")){surahCache=new JSONArray(read(in));}}return surahCache;}
    private void gapDialog(String name,int ayahs){new AlertDialog.Builder(this).setTitle("سورة "+name).setMessage("عدد آيات السورة "+ar(ayahs)+".\n\nلا توجد في هذا الإصدار مقاطع موثقة لهذه السورة: الفهرس الحالي يغطي ١٠ سور فقط وفق بيانات الركوعات المنشورة. لا تُنشأ حدود مقاطع هنا لأن ذلك يعني تقسيمًا غير موثق؛ الفراغ مُسجّل لا مُخفى.").setPositiveButton("إغلاق",null).show();}
    private void display(TextView t,List<String> a,Passage p){StringBuilder b=new StringBuilder();for(int i=0;i<a.size();i++){if(i>0)b.append("  ");b.append(a.get(i)).append(" ﴿").append(ar(p.a+i)).append("﴾");}t.setText(b.toString());}
    private ArrayList<String> fetch(Passage p)throws Exception{
        String[] all=QuranText.surah(this,p.s);
        ArrayList<String> out=new ArrayList<>();
        for(int n=p.a;n<=p.b;n++){if(n<1||n>all.length)throw new IOException("range");String t=all[n-1];if(t==null||t.trim().isEmpty())throw new IOException("verse");out.add(t);}
        if(out.size()!=p.count())throw new IOException("count");
        return out;
    }
    private ArrayList<String> fetchRemote(Passage p)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL("https://api.alquran.cloud/v1/surah/"+p.s+"/quran-uthmani").openConnection();c.setConnectTimeout(7000);c.setReadTimeout(10000);try{if(c.getResponseCode()!=200)throw new IOException("HTTP");JSONObject j;try(InputStream in=c.getInputStream()){j=new JSONObject(read(in));}JSONObject d=j.getJSONObject("data");if(j.getInt("code")!=200||d.getInt("number")!=p.s||!d.getJSONObject("edition").getString("identifier").equals("quran-uthmani"))throw new IOException("edition");JSONArray a=d.getJSONArray("ayahs");ArrayList<String> out=new ArrayList<>();for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);int n=v.getInt("numberInSurah");if(n>=p.a&&n<=p.b){String text=v.getString("text");if(n!=p.a+out.size()||text.trim().isEmpty())throw new IOException("verse");out.add(text);}}if(out.size()!=p.count())throw new IOException("count");return out;}finally{c.disconnect();}}
    private String buildLabel(){try{return "نسخة "+getPackageManager().getPackageInfo(getPackageName(),0).versionName+" ("+getPackageManager().getPackageInfo(getPackageName(),0).versionCode+")";}catch(Exception e){return "نسخة 0.1.1 (2)";}}
    private void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){Toast.makeText(this,"لا يوجد تطبيق لفتح الرابط",Toast.LENGTH_SHORT).show();}}
    private void showMushafPage(int page){colors();root=vertical();root.setBackgroundColor(paper);setContentView(root);
        LinearLayout header=horizontal();header.setPadding(dp(12),dp(5),dp(12),dp(5));
        weight(header,action("→ العودة إلى المقطع",()->{if(current!=null)showPassage(current);else render();}));
        header.addView(action(dark?"فاتح":"ليلي",()->{dark=!dark;showMushafPage(page);}));
        header.addView(text(buildLabel(),10,muted,false));add(root,header);divider(root);
        float density=getResources().getDisplayMetrics().density;
        View real=MushafPage.available(this)?new MushafPage(this,page,ink,accent,Color.parseColor(dark?"#75837B":"#85887E"),current!=null?current.s:0,current!=null?current.a:0,current!=null?current.b:0):null;
        ScrollView sc=new ScrollView(this);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        if(real!=null){sc.addView(real);return;}
        LinearLayout l=vertical();l.setPadding(dp(22),dp(8),dp(22),dp(28));sc.addView(l);
        heading(l,"صفحة "+ar(page),"صفحة المصحف المطبوع في مصحف المدينة، عدد الصفحات ٦٠٤.");
        StringBuilder rows=new StringBuilder();
        try{JSONArray all=allPages();for(int i=0;i<all.length();i++){JSONObject o=all.getJSONObject(i);if(o.optInt("page",0)!=page)continue;JSONArray rs=o.getJSONArray("ranges");JSONArray sa=allSurahs();for(int j=0;j<rs.length();j++){JSONObject r=rs.getJSONObject(j);String nm="";for(int k=0;k<sa.length();k++){JSONObject so=sa.getJSONObject(k);if(so.getInt("n")==r.getInt("surah"))nm=so.getString("name");}if(rows.length()>0)rows.append("\n");rows.append(nm).append(" · ").append(ar(r.getInt("start"))).append("–").append(ar(r.getInt("end")));}}}catch(Exception e){}
        if(rows.length()>0){add(l,text("الآيات في هذه الصفحة",15,ink,true));space(l,6);add(l,text(rows.toString(),14,muted,false));}
        divider(l);space(l,16);
        add(l,text("حالة عرض الصفحة",18,ink,true));space(l,6);
        add(l,text("هذا الإصدار لا يحتوي خطوط صفحات المصحف، لذلك لا يُرسم شكل الصفحة المطبوعة. الإصدار الذي يُبنى بخطوط الصفحات يرسمها، والمستودع العام يبقى بلا ملفات لا يسمح ترخيصها بنشرها.",14,muted,false));
        divider(l);space(l,12);
        add(l,text("إسناد: حدود الصفحات وفق تقسيم مصحف المدينة (٦٠٤ صفحة) لمصحف QCF الإصدار الثاني. خطوط الصفحات عند تضمينها هي خطوط مجمع الملك فهد لطباعة المصحف الشريف، غير معدَّلة.",12,muted,false));
        add(l,action("عرض نص المقطع",()->{if(current!=null)showPassage(current);else render();}));
    }
    private void about(){new AlertDialog.Builder(this).setTitle("عن مِحراب والمصادر").setMessage("نسخة تطويرية لاكتشاف المقاطع القرآنية.\n\n"
            +"نص القرآن: رسم عثماني (رواية حفص)، مضمّن في التطبيق ويعمل دون إنترنت. المصدر: مشروع تنزيل tanzil.net، برخصة المشاع الإبداعي بالنسب CC BY 3.0، عبر Al Quran Cloud (quran-uthmani).\n"
            +"حدود المقاطع: بيانات الركوعات المنشورة (gaitco/quran-database، رخصة MIT)، مع توثيق Quran Foundation.\n"
            +"البسملة: تُعرض عنوانًا للسورة ولا تُدمج في الآية الأولى.\n\n"
            +"لا توجد حسابات أو حفظ أو متابعة أو خطط. التصنيفات الموضوعية تحريرية أولية، ولا يُدّعى مراجعة علمية للمقاطع بوصفها مقاطع صلاة معتمدة.").setPositiveButton("إغلاق",null).setNeutralButton("مصدر البيانات",(d,w)->open(DATA_SOURCE)).show();}
    @Override public void onBackPressed(){if(reader){render();}else if(groupSurah!=0||!groupTopic.isEmpty()){groupSurah=0;groupTopic="";range=0;query="";render();}else if(page!=0){page=0;query="";range=0;render();}else super.onBackPressed();}
    @Override protected void onDestroy(){generation++;io.shutdownNow();super.onDestroy();}
}
