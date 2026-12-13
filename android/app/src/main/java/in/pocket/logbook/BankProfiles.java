package in.pocket.logbook;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

final class BankProfiles {
    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sms_banks(id INTEGER PRIMARY KEY,name TEXT NOT NULL COLLATE NOCASE UNIQUE,sample TEXT NOT NULL,enabled INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE sms_senders(sender TEXT PRIMARY KEY,bank_id INTEGER NOT NULL)");
    }

    static void addUtkarsh(SQLiteDatabase db) {
        String name="Utkarsh Small Finance Bank";
        String example="Dear Customer, your SuperCard 1234 debited for INR 20.00 on 10 Dec 09:43 PM for UPI - 123456789012. To dispute call 18000000000 - Utkarsh SFBL";
        db.execSQL("INSERT OR IGNORE INTO sms_banks(name,sample,enabled) VALUES(?,?,1)",new Object[]{name,example});
        String[] senders={"JK-UTKBNK-S","JD-UTKBNK-S","JX-UTKBNK-S","JX-UTKSPR-S","JK-UTKSPR-S","JM-UTKSPR-S","JD-UTKSPR-S","VA-UTKSPR-S","VM-UTKSPR-S","VK-UTKSPR-S","CP-UTKSPR-S","AD-UTKSPR-S","AX-UTKSPR-S"};
        for(String sender:senders){
            db.execSQL("INSERT OR IGNORE INTO sms_senders(sender,bank_id) SELECT ?,id FROM sms_banks WHERE name=?",new Object[]{sender,name});
        }
    }

    static List<Map<String,Object>> list(SQLiteDatabase db) {
        List<Map<String,Object>> result=new ArrayList<>();
        try(Cursor rows=db.rawQuery("SELECT id,name,sample,enabled FROM sms_banks ORDER BY name",null)){
            while(rows.moveToNext()){
                Map<String,Object> bank=new HashMap<>();
                String id=rows.getString(0);
                bank.put("id",rows.getLong(0));
                bank.put("name",rows.getString(1));
                bank.put("sample",rows.getString(2));
                bank.put("enabled",rows.getInt(3)!=0);
                List<String> senders=new ArrayList<>();
                try(Cursor ids=db.rawQuery("SELECT sender FROM sms_senders WHERE bank_id=? ORDER BY sender",new String[]{id})){
                    while(ids.moveToNext())senders.add(ids.getString(0));
                }
                bank.put("senders",senders);
                result.add(bank);
            }
        }
        return result;
    }

    static String resolve(SQLiteDatabase db,String sender){
        if(sender==null)return null;
        try(Cursor c=db.rawQuery("SELECT name FROM sms_senders JOIN sms_banks ON bank_id=id WHERE enabled=1 AND sender=?",new String[]{sender.trim().toUpperCase(Locale.ROOT)})){
            return c.moveToFirst()?c.getString(0):null;
        }
    }

    static void save(SQLiteDatabase db,Number id,String name,String ids,String sample){
        name=name.trim();
        if(name.isEmpty() || name.length()>80)throw new IllegalArgumentException("Enter a bank name (up to 80 characters)");
        Set<String> senders=new LinkedHashSet<>(Arrays.asList(ids.trim().toUpperCase(Locale.ROOT).split("[,;\\s]+")));
        for(String sender:senders){
            if(!sender.matches("[A-Z0-9][A-Z0-9+.-]{1,39}"))throw new IllegalArgumentException("Enter full sender IDs separated by commas or new lines");
            if(Rules.SENDERS.contains(sender))throw new IllegalArgumentException(sender+" already belongs to Kotak");
        }
        if(sample.length()>16384)throw new IllegalArgumentException("Use one SMS sample under 16,384 characters");
        db.beginTransaction();
        try{
            ContentValues bank=new ContentValues();
            bank.put("name",name);bank.put("sample",sample);
            long key;
            if(id==null)key=db.insertOrThrow("sms_banks",null,bank);
            else{
                key=id.longValue();
                if(db.update("sms_banks",bank,"id=?",new String[]{Long.toString(key)})!=1)throw new IllegalArgumentException("Bank no longer exists");
                db.delete("sms_senders","bank_id=?",new String[]{Long.toString(key)});
            }
            for(String sender:senders)db.execSQL("INSERT INTO sms_senders(sender,bank_id) VALUES(?,?)",new Object[]{sender,key});
            db.setTransactionSuccessful();
        }catch(android.database.sqlite.SQLiteConstraintException duplicate){
            throw new IllegalArgumentException("This bank name or a sender ID is already in use");
        }finally{db.endTransaction();}
    }
}
