package in.pocket.logbook;
import android.app.*;
import android.content.*;
import android.database.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.*;
public class Main extends Activity {
 Ledger db; SharedPreferences prefs; LinearLayout page; int unit;
 BroadcastReceiver refresh=new BroadcastReceiver(){public void onReceive(Context c,Intent i){draw();}};
 protected void onCreate(Bundle b){
  super.onCreate(b);db=new Ledger(this);prefs=getSharedPreferences("settings",0);
  unit=Math.round(getResources().getDisplayMetrics().density);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f6f1);
  page=box();scroll.addView(page);setContentView(scroll);
  scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
 }
 protected void onStart(){super.onStart();IntentFilter f=new IntentFilter("in.pocket.logbook.CHANGED");if(Build.VERSION.SDK_INT>=33)registerReceiver(refresh,f,4);else registerReceiver(refresh,f);draw();}
 protected void onStop(){unregisterReceiver(refresh);super.onStop();}
 protected void onDestroy(){db.close();super.onDestroy();}
 LinearLayout box(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);int p=16*unit;l.setPadding(p,p,p,p);return l;}
 TextView label(LinearLayout l,String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,5*unit,0,5*unit);l.addView(t);return t;
 }
 void button(LinearLayout l,String s,View.OnClickListener click){
  Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setOnClickListener(click);l.addView(b);
 }
 String money(long a){return NumberFormat.getCurrencyInstance(new Locale("en","IN")).format(java.math.BigDecimal.valueOf(a,2));}
 String date(long t,String pattern){return new SimpleDateFormat(pattern,Locale.ENGLISH).format(new Date(t));}
 String source(String pkg){for(int i=0;i<4;i++)if(Alerts.apps[i].equals(pkg))return new String[]{"Google Pay","PhonePe","Paytm","Kotak"}[i];return pkg;}
 void draw(){
  page.removeAllViews();int ink=0xff123f37;
  label(page,"Pocket Ledger",28,ink).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout hero=box();hero.setBackgroundColor(ink);page.addView(hero);
  long now=System.currentTimeMillis(),today=0,month=0;
  TextView title=label(page,"",18,ink);
  try(Cursor x=db.getReadableDatabase().rawQuery("SELECT * FROM entries ORDER BY review DESC, coalesce(bankDate,date(time/1000,'unixepoch','localtime')) DESC,time DESC",null)){
   title.setText(x.getCount()==0?"No expenses yet":"Expenses   ·   Tap to manage");
   while(x.moveToNext()){
    long id=x.getLong(0),a=x.getLong(1),t=x.getLong(2);boolean review=x.getInt(6)==1;
    String day=x.getString(7);
    String ledgerDate=day==null?date(t,"yyyy-MM-dd"):day;
    if(!review){
     if(ledgerDate.equals(date(now,"yyyy-MM-dd")))today+=a;
     if(ledgerDate.startsWith(date(now,"yyyy-MM")))month+=a;
    }
    String name=x.getString(3);String line=(name.isEmpty()?"Expense":name)+"   ·   "+money(a);
    TextView row=label(page,(review?"Possible duplicate • Excluded\n":"")+line+"\n"+(day==null?date(t,"d MMM yyyy, h:mm a"):java.time.LocalDate.parse(day).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy",Locale.ENGLISH)))+"  ·  "+source(x.getString(4)),16,review?0xff964500:ink);
    row.setBackgroundColor(Color.WHITE);row.setPadding(12*unit,12*unit,12*unit,12*unit);
    row.setOnClickListener(v->{
     AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(line).setNegativeButton("Cancel",null)
      .setNeutralButton("Delete",(q,k)->{db.getWritableDatabase().delete("entries","id=?",new String[]{""+id});draw();});
     if(review)dialog.setPositiveButton("Count separately",(q,k)->{db.getWritableDatabase().execSQL("UPDATE entries SET review=0 WHERE id=?",new Object[]{id});draw();});
     dialog.show();
    });
   }
  }
  label(hero,"TODAY   /   "+date(now,"d MMM"),14,0xffb9f5ce);
  label(hero,money(today),34,Color.WHITE);
  label(hero,date(now,"MMMM")+" total    "+money(month),18,Color.WHITE);
  button(hero,"+  Add expense",v->manual());
  button(hero,"Automatic tracking",v->settings());
 }
 void manual(){
  LinearLayout l=box();EditText amount=new EditText(this),name=new EditText(this);
  amount.setHint("Amount in ₹");amount.setInputType(8194);name.setHint("Merchant or note");l.addView(amount);l.addView(name);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle("New expense").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",null).show();
  dlg.getButton(-1).setOnClickListener(v->{
   long a;try{a=new java.math.BigDecimal(amount.getText().toString()).movePointRight(2).longValueExact();if(a<=0)throw new NumberFormatException();}
   catch(Exception e){amount.setError("Enter a positive amount with up to 2 decimals");return;}
   db.getWritableDatabase().execSQL("INSERT INTO entries VALUES(NULL,?,?,?,'Manual','',0,NULL)",new Object[]{a,System.currentTimeMillis(),name.getText().toString()});dlg.dismiss();draw();
  });
 }
 void settings(){
  LinearLayout l=box();ScrollView sc=new ScrollView(this);sc.addView(l);
  label(l,"Kotak SMS sender  ·  "+Rules.KOTAK_SENDER,16,Color.DKGRAY);
  button(l,"Enable Kotak SMS",v->{
   prefs.edit().putString("sender",Rules.KOTAK_SENDER).apply();
   if(checkSelfPermission("android.permission.RECEIVE_SMS")!=0)requestPermissions(new String[]{"android.permission.RECEIVE_SMS"},1);
   else Toast.makeText(this,"Kotak SMS tracking enabled",0).show();
  });
  button(l,"Stop SMS tracking",v->{prefs.edit().remove("sender").apply();Toast.makeText(this,"Kotak SMS tracking stopped",0).show();});
  label(l,"Notification access is broad. Only checked apps are processed. UPI apps may include other banks. Leave them off for Kotak only.",15,Color.DKGRAY);
  for(String pkg:Alerts.apps){
   CheckBox b=new CheckBox(this);b.setText(source(pkg));b.setChecked(prefs.getBoolean(pkg,false));b.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(pkg,on).apply());l.addView(b);
  }
  button(l,"Open notification access",v->startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
  new AlertDialog.Builder(this).setTitle("Automatic tracking").setView(sc).setPositiveButton("Done",null).show();
 }
}
