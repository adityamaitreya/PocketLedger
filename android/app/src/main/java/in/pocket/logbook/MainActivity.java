package in.pocket.logbook;

import android.content.*;
import android.os.Build;
import android.provider.Settings;
import java.util.*;
import io.flutter.embedding.android.FlutterActivity;
import io.flutter.embedding.engine.FlutterEngine;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.MethodChannel;

public class MainActivity extends FlutterActivity {
    private MethodChannel channel;
    private MethodChannel.Result sampleRequest;
    @Override protected void onActivityResult(int code,int status,Intent data){
        super.onActivityResult(code,status,data);
        if(code!=72 || sampleRequest==null)return;
        MethodChannel.Result result=sampleRequest;
        sampleRequest=null;
        if(status!=RESULT_OK||data==null||data.getData()==null){result.success(null);return;}
        try(java.io.InputStream input=getContentResolver().openInputStream(data.getData());
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            int n;
            while((n=input.read(buf))!=-1){
                if(out.size()+n>16384)throw new java.io.IOException("Choose a text file under 16 KB");
                out.write(buf,0,n);
            }
            result.success(out.toString("UTF-8").replaceFirst("^\uFEFF",""));
        }catch(Exception err){result.error("sample",err.getMessage(),null);}
    }
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) { channel.invokeMethod("changed", null); }
    };

    @Override public void configureFlutterEngine(FlutterEngine engine) {
        super.configureFlutterEngine(engine);
        channel = new MethodChannel(engine.getDartExecutor().getBinaryMessenger(), "pocket/ledger");
        channel.setMethodCallHandler((call, result) -> {
            SharedPreferences prefs = getSharedPreferences("settings", 0);
            try (Ledger ledger = new Ledger(this)) {
                switch (call.method) {
                    case "state":
                        Map<String,Object> state = new HashMap<>();
                        state.put("rows", Ledger.rows(ledger.getReadableDatabase(),
                            "SELECT e.*,m.id AS moveId,p.name AS udhari FROM entries e LEFT JOIN money_moves m ON m.entry_id=e.id LEFT JOIN people p ON p.id=m.person_id"
                            +" ORDER BY e.review DESC,coalesce(e.bankDate,date(coalesce(e.eventAt,e.time)/1000,'unixepoch','localtime')) DESC,coalesce(e.eventAt,e.time) DESC,e.id DESC"));
                        Moves.state(ledger.getReadableDatabase(), state);
                        state.put("banks", BankProfiles.list(ledger.getReadableDatabase()));
                        state.put("senders", new ArrayList<>(Rules.SENDERS));
                        state.put("enabled", prefs.contains("sender"));
                        state.put("granted", checkSelfPermission(android.Manifest.permission.RECEIVE_SMS)==0);
                        Map<String,Boolean> apps = new LinkedHashMap<>();
                        for(String pkg:Alerts.apps) apps.put(pkg,prefs.getBoolean(pkg,false));
                        state.put("apps",apps);
                        result.success(state);
                        return;
                    case "sampleFile":
                        if(sampleRequest!=null)throw new IllegalStateException("File picker already open");
                        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("text/plain").addCategory(Intent.CATEGORY_OPENABLE);
                        startActivityForResult(picker,72);
                        sampleRequest=result;
                        return;
                    case "previewSms":
                        Rules parsed=Rules.parseSms((String)call.arguments);
                        if(parsed==null){result.success(null);return;}
                        Map<String,Object> preview=new HashMap<>();
                        preview.put("amount",parsed.amount);preview.put("merchant",parsed.merchant);
                        preview.put("incoming",parsed.incoming);
                        preview.put("ref",parsed.ref);result.success(preview);return;
                    case "saveBank":
                        BankProfiles.save(ledger.getWritableDatabase(),call.argument("id"),call.argument("name"),call.argument("senders"),call.argument("sample"));
                        break;
                    case "bankEnabled":
                        boolean enabled=Boolean.TRUE.equals(call.argument("enabled"));
                        ledger.getWritableDatabase().execSQL("UPDATE sms_banks SET enabled=? WHERE id=?",new Object[]{enabled?1:0,call.argument("id")});
                        if(enabled && checkSelfPermission(android.Manifest.permission.RECEIVE_SMS)!=0)
                            requestPermissions(new String[]{android.Manifest.permission.RECEIVE_SMS},41);
                        break;
                    case "sms":
                        if (Boolean.TRUE.equals(call.arguments)) {
                            prefs.edit().putString("sender","KOTAKB").apply();
                            if(checkSelfPermission(android.Manifest.permission.RECEIVE_SMS)!=0)
                                requestPermissions(new String[]{android.Manifest.permission.RECEIVE_SMS},41);
                        } else prefs.edit().remove("sender").apply();
                        break;
                    case "permissions":
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));
                        break;
                    case "access":
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                        break;
                    case "app":
                        String pkg = call.argument("pkg");
                        if(Arrays.asList(Alerts.apps).contains(pkg))
                            prefs.edit().putBoolean(pkg, Boolean.TRUE.equals(call.argument("on"))).apply();
                        break;
                    case "categorize":
                        Number expenseId=call.argument("id");
                        ledger.categorize(expenseId.longValue(),call.argument("category"),Boolean.TRUE.equals(call.argument("remember")));
                        break;
                    case "edit":
                    case "add":
                        long cents = Ledger.paise(call.argument("amount"));
                        ContentValues entry = new ContentValues();
                        entry.put("amount",cents);
                        entry.put("name",(String)call.argument("name"));
                        entry.put("category",(String)call.argument("category"));
                        entry.put("payment",(String)call.argument("payment"));
                        entry.put("note",(String)call.argument("note"));
                        Number eventAt=call.argument("eventAt");
                        if(eventAt!=null){
                            entry.put("eventAt",eventAt.longValue());
                            entry.put("timeKind","manual");
                        }
                        String day = call.argument("date");
                        if(day!=null) entry.put("bankDate", java.time.LocalDate.parse(day).toString());
                        if(call.method.equals("edit")){
                            Moves.editEntry(ledger.getWritableDatabase(),call.argument("id"),entry);
                        } else {
                            entry.put("source","Manual");
                            entry.put("review",0);
                            entry.put("ref","");
                            entry.put("time",System.currentTimeMillis());
                            ledger.getWritableDatabase().insertOrThrow("entries",null,entry);
                        }
                        break;
                    case "delete":
                    case "saveMove":
                    case "confirmIncoming":
                    case "deleteMove":
                    case "entryToUdhari":
                    case "entryToIncoming":
                    case "savePerson":
                    case "deletePerson":
                    case "settle":
                        change(ledger.getWritableDatabase(), call);
                        break;
                    case "confirm":
                        ledger.getWritableDatabase().execSQL("UPDATE entries SET review=0 WHERE id=?",new Object[]{call.arguments});
                        break;
                    default: result.notImplemented(); return;
                }
                result.success(null);
            } catch (RuntimeException ex) { result.error("ledger",ex.getMessage(),null); }
        });
    }
    /** Runs one change to the linked ledger tables. It is saved completely or not at all. */
    private static void change(android.database.sqlite.SQLiteDatabase db, MethodCall call) {
        db.beginTransaction();
        try {
            switch (call.method) {
                case "delete": Moves.deleteEntry(db, call.arguments); break;
                case "saveMove": Moves.save(db, call.arguments()); break;
                case "confirmIncoming": Moves.confirm(db, call.arguments()); break;
                case "deleteMove": Moves.delete(db, call.arguments); break;
                case "entryToUdhari": Moves.lendEntry(db, call.arguments()); break;
                case "entryToIncoming": Moves.creditEntry(db, call.arguments); break;
                case "savePerson": Moves.savePerson(db, call.arguments()); break;
                case "deletePerson": Moves.deletePerson(db, call.arguments); break;
                case "settle": Moves.settle(db, call.arguments); break;
                default: throw new IllegalArgumentException(call.method);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    @Override protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter("in.pocket.logbook.CHANGED");
        if(Build.VERSION.SDK_INT>=33) registerReceiver(changes,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(changes,filter);
    }
    @Override protected void onStop() { unregisterReceiver(changes); super.onStop(); }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==41) channel.invokeMethod("changed",null);
    }
}
