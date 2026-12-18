package in.pocket.logbook;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
class Ledger extends SQLiteOpenHelper{
 Ledger(Context c){super(c,"ledger.db",null,8);}
 private static final String CREATE_PAYEES="CREATE TABLE payee_categories(payee TEXT PRIMARY KEY,category TEXT NOT NULL)";
 public void onCreate(SQLiteDatabase db){
  db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY,amount INTEGER,time INTEGER,name TEXT,source TEXT,ref TEXT,review INTEGER,bankDate TEXT,category TEXT,payment TEXT,note TEXT,eventAt INTEGER,timeKind TEXT)");
  BankProfiles.create(db);
  BankProfiles.addUtkarsh(db);
  db.execSQL(CREATE_PAYEES);
  db.execSQL("CREATE TABLE seen(token TEXT PRIMARY KEY)");
  Moves.create(db,System.currentTimeMillis());
 }
 public void onUpgrade(SQLiteDatabase db,int a,int b){if(a<2)db.execSQL("ALTER TABLE entries ADD COLUMN bankDate TEXT");
  if(a<3){
   db.execSQL("ALTER TABLE entries ADD COLUMN category TEXT");
   db.execSQL("ALTER TABLE entries ADD COLUMN payment TEXT");
   db.execSQL("ALTER TABLE entries ADD COLUMN note TEXT");
  }
  if(a<6)BankProfiles.create(db);
  if(a<7)BankProfiles.addUtkarsh(db);
  if(a<5)db.execSQL(CREATE_PAYEES);
  if(a<4){
   db.execSQL("ALTER TABLE entries ADD COLUMN eventAt INTEGER");
   db.execSQL("ALTER TABLE entries ADD COLUMN timeKind TEXT");
  }
  if(a<8)Moves.create(db,System.currentTimeMillis());
 }
 static java.util.List<java.util.Map<String,Object>> rows(SQLiteDatabase db,String sql,String... args){
  java.util.List<java.util.Map<String,Object>> rows=new java.util.ArrayList<>();
  try(Cursor c=db.rawQuery(sql,args)){
   while(c.moveToNext()){
    java.util.Map<String,Object> row=new java.util.HashMap<>();
    for(int i=0;i<c.getColumnCount();i++)
     row.put(c.getColumnName(i),c.getType(i)==Cursor.FIELD_TYPE_INTEGER?c.getLong(i):c.getString(i));
    rows.add(row);
   }
  }
  return rows;
 }
 static long paise(String amount){
  long paise;
  try{paise=new java.math.BigDecimal(amount).movePointRight(2).longValueExact();}
  catch(ArithmeticException|NumberFormatException invalid){throw new IllegalArgumentException("Enter an amount with up to two decimal places");}
  if(paise<=0)throw new IllegalArgumentException("Enter a positive amount");
  return paise;
 }
 void categorize(long id,String category,boolean remember){
  if(category==null || category.trim().isEmpty())throw new IllegalArgumentException("Choose a category");
  SQLiteDatabase db=getWritableDatabase();
  db.beginTransaction();
  try(Cursor row=db.rawQuery("SELECT name FROM entries WHERE id=? AND source!='Manual'",new String[]{Long.toString(id)})){
   if(!row.moveToFirst())throw new IllegalArgumentException("Expense no longer available");
   String payee=row.getString(0);
   db.execSQL("UPDATE entries SET category=? WHERE id=?",new Object[]{category,id});
   if(remember && payee!=null && !payee.trim().isEmpty())
    db.execSQL("INSERT OR REPLACE INTO payee_categories(payee,category) VALUES(lower(trim(?)),?)",new Object[]{payee,category});
   db.setTransactionSuccessful();
  }finally{db.endTransaction();}
 }
 static synchronized void capture(Context c,String text,String source,String event,long messageTime){
  boolean sms="SMS".equals(source)||source.endsWith(" · SMS");
  Rules r=sms?Rules.parseSms(text,messageTime):Rules.parseAlert(text);
  if(r==null)return;
  try(Ledger l=new Ledger(c)){
   SQLiteDatabase d=l.getWritableDatabase();
   long now=System.currentTimeMillis();
   Long eventAt=r.transactionTime!=null?r.transactionTime:(messageTime>0?Long.valueOf(messageTime):null);
   String kind=r.transactionTime!=null?"bank":(sms?"sms":"notification");
   d.beginTransaction();
   try{
    String key=java.util.UUID.nameUUIDFromBytes((event+":"+r.amount+":"+r.ref+":"+r.merchant).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    ContentValues v=new ContentValues();v.put("token",key);
    if(d.insertWithOnConflict("seen",null,v,SQLiteDatabase.CONFLICT_IGNORE)==-1)return;
    if(r.incoming){
     Moves.capture(d,r,source,sms,now,eventAt);
     d.setTransactionSuccessful();
    }else{
    int state=0;
    try(Cursor x=d.rawQuery("SELECT ref,name,time,source,id FROM entries WHERE source!='Manual' AND amount=? AND (time>=? OR (ref!='' AND ref=?))",new String[]{""+r.amount,""+(now-300000),r.ref})){
     while(x.moveToNext()){
      String previous=x.getString(3);
      if(sms && !source.equals(previous) && ("SMS".equals(previous)||previous.endsWith(" · SMS")))continue;
      state=Math.max(state,r.match(x.getString(0),x.getString(1),Math.abs(now-x.getLong(2)),!source.equals(x.getString(3))));
      if(state==2){
       if(sms && eventAt!=null)
        d.execSQL("UPDATE entries SET eventAt=?,timeKind=? WHERE id=? AND (timeKind IS NULL OR timeKind='notification' OR (timeKind='sms' AND ?='bank'))",new Object[]{eventAt,kind,x.getLong(4),kind});
       if(r.bankDate!=null)d.execSQL("UPDATE entries SET bankDate=?,name=coalesce(nullif(?,''),name) WHERE id=?",new Object[]{r.bankDate,r.merchant,x.getLong(4)});
       if(x.getString(0).isEmpty()&&!r.ref.isEmpty())d.execSQL("UPDATE entries SET ref=? WHERE id=?",new Object[]{r.ref,x.getLong(4)});
       d.execSQL("UPDATE entries SET category=(SELECT category FROM payee_categories WHERE payee=lower(trim(?))) WHERE id=? AND category IS NULL",new Object[]{r.merchant,x.getLong(4)});
       break;
      }
     }
    }
    if(state!=2)d.execSQL("INSERT INTO entries(amount,time,name,source,ref,review,bankDate,eventAt,timeKind,category) VALUES(?,?,?,?,?,?,?,?,?,(SELECT category FROM payee_categories WHERE payee=lower(trim(?))))",new Object[]{r.amount,now,r.merchant,source,r.ref,state,r.bankDate,eventAt,kind,r.merchant});
    d.setTransactionSuccessful();
    }
   }finally{d.endTransaction();}
  }
  c.sendBroadcast(new Intent("in.pocket.logbook.CHANGED").setPackage(c.getPackageName()));
 }
}
