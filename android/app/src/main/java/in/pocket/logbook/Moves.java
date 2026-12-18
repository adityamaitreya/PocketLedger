package in.pocket.logbook;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** Money received, and udhari (money lent to or borrowed from a person). */
final class Moves {
    /** money_moves.review: 0 is counted, the others wait for the user and count nowhere. */
    static final int COUNTED=0, POSSIBLE_DUPLICATE=1, POSSIBLE_REPAYMENT=2;

    // Positive: the person owes me. Negative: I owe the person.
    private static final String BALANCE="coalesce((SELECT sum(CASE WHEN kind IN ('lent','repaid') THEN amount ELSE -amount END)"
        +" FROM money_moves WHERE person_id=people.id AND review=0),0)";

    static void create(SQLiteDatabase db,long now) {
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY,name TEXT NOT NULL COLLATE NOCASE UNIQUE,phone TEXT,note TEXT)");
        db.execSQL("CREATE TABLE money_moves(id INTEGER PRIMARY KEY,"
            +"kind TEXT NOT NULL CHECK(kind IN ('add','lent','borrowed','received','repaid')),"
            +"amount INTEGER NOT NULL CHECK(amount>0),person_id INTEGER,entry_id INTEGER UNIQUE,name TEXT,"
            +"time INTEGER NOT NULL,eventAt INTEGER,note TEXT,source TEXT NOT NULL,ref TEXT NOT NULL DEFAULT '',"
            +"review INTEGER NOT NULL DEFAULT 0,CHECK((kind='add')=(person_id IS NULL)))");
        // Net spend counts what is recorded from this moment, so it starts at zero.
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY,value INTEGER NOT NULL)");
        db.execSQL("INSERT INTO meta(key,value) VALUES('totalsFrom',?)",new Object[]{now});
    }

    static void state(SQLiteDatabase db,Map<String,Object> state) {
        List<Map<String,Object>> people=Ledger.rows(db,"SELECT people.*,"+BALANCE+" AS balance,"
            +"(SELECT count(*) FROM money_moves WHERE person_id=people.id) AS moves FROM people ORDER BY name COLLATE NOCASE");
        List<Map<String,Object>> moves=Ledger.rows(db,"SELECT m.*,p.name AS person FROM money_moves m LEFT JOIN people p ON p.id=m.person_id"
            +" ORDER BY coalesce(m.eventAt,m.time) DESC,m.id DESC");
        for(Map<String,Object> move:moves)
            if(((Number)move.get("review")).intValue()!=COUNTED)move.put("suggest",debtor(people,(String)move.get("name")));
        state.put("people",people);
        state.put("moves",moves);
        state.put("totalsFrom",android.database.DatabaseUtils.longForQuery(db,"SELECT value FROM meta WHERE key='totalsFrom'",null));
    }

    /** The person with open udhari whose name fits best, or null. */
    private static Long debtor(List<Map<String,Object>> people,String name) {
        Long best=null;
        int score=0;
        for(Map<String,Object> person:people) {
            if(((Number)person.get("balance")).longValue()<=0)continue;
            int match=Rules.nameMatch(name,(String)person.get("name"));
            if(match>score){score=match;best=((Number)person.get("id")).longValue();}
        }
        return best;
    }
    private static Long debtor(SQLiteDatabase db,String name) {
        return debtor(Ledger.rows(db,"SELECT id,name,"+BALANCE+" AS balance FROM people"),name);
    }

    /** Stores one incoming payment. Runs inside the capture transaction, after the seen-token check. */
    static void capture(SQLiteDatabase db,Rules r,String source,boolean sms,long now,Long eventAt) {
        int state=0;
        try(Cursor x=db.rawQuery("SELECT id,ref,name,time,source FROM money_moves WHERE source!='Manual' AND entry_id IS NULL"
                +" AND amount=? AND (time>=? OR (ref!='' AND ref=?))",new String[]{""+r.amount,""+(now-300000),r.ref})) {
            while(x.moveToNext()) {
                String previous=x.getString(4);
                if(sms && !source.equals(previous) && ("SMS".equals(previous)||previous.endsWith(" · SMS")))continue;
                // Banks and apps shorten or space the same payer name differently.
                String name=Rules.nameMatch(r.merchant,x.getString(2))>=2?r.merchant:x.getString(2);
                state=Math.max(state,r.match(x.getString(1),name,Math.abs(now-x.getLong(3)),!source.equals(previous)));
                if(state==2) {
                    db.execSQL("UPDATE money_moves SET ref=coalesce(nullif(ref,''),?),name=coalesce(nullif(name,''),?) WHERE id=?",
                        new Object[]{r.ref,r.merchant,x.getLong(0)});
                    return;
                }
            }
        }
        ContentValues move=new ContentValues();
        move.put("kind","add");
        move.put("amount",r.amount);
        move.put("name",r.merchant);
        move.put("time",now);
        move.put("eventAt",eventAt);
        move.put("source",source);
        move.put("ref",r.ref);
        move.put("review",state==1?POSSIBLE_DUPLICATE:debtor(db,r.merchant)!=null?POSSIBLE_REPAYMENT:COUNTED);
        db.insertOrThrow("money_moves",null,move);
    }

    private static String text(Object value,int limit) {
        String text=value==null?"":value.toString().trim();
        if(text.length()>limit)throw new IllegalArgumentException("Use up to "+limit+" characters");
        return text;
    }
    private static long id(Object value) {
        if(!(value instanceof Number))throw new IllegalArgumentException("Nothing selected");
        return ((Number)value).longValue();
    }
    private static String personName(Object value) {
        String name=text(value,80).replaceAll("\\s+"," ");
        if(name.isEmpty())throw new IllegalArgumentException("Enter the person's name");
        return name;
    }

    /** Uses args.personId, or finds or creates the person called args.person. */
    private static long person(SQLiteDatabase db,Map<String,Object> args) {
        boolean known=args.get("personId")!=null;
        String value=known?Long.toString(id(args.get("personId"))):personName(args.get("person"));
        try(Cursor c=db.rawQuery("SELECT id FROM people WHERE "+(known?"id":"name")+"=?",new String[]{value})) {
            if(c.moveToFirst())return c.getLong(0);
        }
        if(known)throw new IllegalArgumentException("Person no longer exists");
        ContentValues person=new ContentValues();
        person.put("name",value);
        return db.insertOrThrow("people",null,person);
    }

    /** Sets the kind and the person it needs. Plain money received has no person. */
    private static void assign(SQLiteDatabase db,Map<String,Object> args,ContentValues move,String... kinds) {
        String kind=(String)args.get("kind");
        if(!Arrays.asList(kinds).contains(kind))throw new IllegalArgumentException("Choose what this money was");
        move.put("kind",kind);
        if("add".equals(kind))move.putNull("person_id");
        else move.put("person_id",person(db,args));
    }

    /** Adds a manual move, or edits one when args.id is set. */
    static void save(SQLiteDatabase db,Map<String,Object> args) {
        ContentValues move=new ContentValues();
        move.put("amount",Ledger.paise((String)args.get("amount")));
        move.put("name",text(args.get("name"),80));
        move.put("note",text(args.get("note"),500));
        move.put("eventAt",id(args.get("eventAt")));
        assign(db,args,move,"add","lent","borrowed","received","repaid");
        if(args.get("id")==null) {
            move.put("source","Manual");
            move.put("time",System.currentTimeMillis());
            db.insertOrThrow("money_moves",null,move);
        } else if(db.update("money_moves",move,"id=? AND source='Manual' AND entry_id IS NULL",new String[]{""+id(args.get("id"))})!=1)
            throw new IllegalArgumentException("Entry no longer available");
    }

    /** The user's decision about a tracked credit: plain income, a repayment or a loan. */
    static void confirm(SQLiteDatabase db,Map<String,Object> args) {
        ContentValues move=new ContentValues();
        assign(db,args,move,"add","received","borrowed");
        move.put("review",COUNTED);
        if(db.update("money_moves",move,"id=? AND source!='Manual' AND entry_id IS NULL",new String[]{""+id(args.get("id"))})!=1)
            throw new IllegalArgumentException("Credit no longer available");
    }

    /** Deletes a move. For a linked expense this makes it count as spending again. */
    static void delete(SQLiteDatabase db,Object id) {
        db.delete("money_moves","id=?",new String[]{""+id(id)});
    }

    private static Map<String,Object> entry(SQLiteDatabase db,long id) {
        List<Map<String,Object>> found=Ledger.rows(db,"SELECT * FROM entries WHERE id=?",""+id);
        if(found.isEmpty())throw new IllegalArgumentException("Expense no longer available");
        return found.get(0);
    }
    /** When the expense happened. A bank date without a time becomes noon on that day. */
    private static long when(Map<String,Object> entry) {
        Number stamp=(Number)(entry.get("eventAt")!=null?entry.get("eventAt"):entry.get("time"));
        if(entry.get("bankDate")==null)return stamp.longValue();
        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        java.time.LocalDate day=java.time.LocalDate.parse((String)entry.get("bankDate"));
        if(java.time.Instant.ofEpochMilli(stamp.longValue()).atZone(zone).toLocalDate().equals(day))return stamp.longValue();
        return day.atTime(12,0).atZone(zone).toInstant().toEpochMilli();
    }
    private static ContentValues fromEntry(Map<String,Object> entry) {
        ContentValues move=new ContentValues();
        move.put("amount",((Number)entry.get("amount")).longValue());
        move.put("name",(String)entry.get("name"));
        move.put("time",((Number)entry.get("time")).longValue());
        move.put("eventAt",when(entry));
        move.put("note",(String)entry.get("note"));
        move.put("source",(String)entry.get("source"));
        move.put("ref",entry.get("ref")==null?"":(String)entry.get("ref"));
        return move;
    }

    /** Links an expense to a person as lent money. The expense row stays, but leaves the spending totals. */
    static void lendEntry(SQLiteDatabase db,Map<String,Object> args) {
        long id=id(args.get("id"));
        ContentValues move=fromEntry(entry(db,id));
        move.put("kind","lent");
        move.put("person_id",person(db,args));
        move.put("entry_id",id);
        db.delete("money_moves","entry_id=?",new String[]{""+id});
        db.insertOrThrow("money_moves",null,move);
        db.execSQL("UPDATE entries SET review=0 WHERE id=?",new Object[]{id});
    }

    /** Moves an expense that was really money received to the credits. */
    static void creditEntry(SQLiteDatabase db,Object entryId) {
        long id=id(entryId);
        ContentValues move=fromEntry(entry(db,id));
        deleteEntry(db,id);
        move.put("kind","add");
        move.put("review",debtor(db,move.getAsString("name"))!=null&&!"Manual".equals(move.getAsString("source"))?POSSIBLE_REPAYMENT:COUNTED);
        db.insertOrThrow("money_moves",null,move);
    }

    static void deleteEntry(SQLiteDatabase db,Object id) {
        String[] key={""+id(id)};
        db.delete("money_moves","entry_id=?",key);
        db.delete("entries","id=?",key);
    }

    /** Edits a manual expense and keeps its linked udhari entry equal to it. */
    static void editEntry(SQLiteDatabase db,Object entryId,ContentValues values) {
        long id=id(entryId);
        String[] key={""+id};
        db.beginTransaction();
        try {
            if(db.update("entries",values,"id=? AND source='Manual'",key)!=1)throw new IllegalArgumentException("Expense no longer available");
            db.update("money_moves",fromEntry(entry(db,id)),"entry_id=?",key);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    static void savePerson(SQLiteDatabase db,Map<String,Object> args) {
        ContentValues person=new ContentValues();
        person.put("name",personName(args.get("name")));
        person.put("phone",text(args.get("phone"),30));
        person.put("note",text(args.get("note"),500));
        try {
            if(args.get("id")==null)db.insertOrThrow("people",null,person);
            else if(db.update("people",person,"id=?",new String[]{""+id(args.get("id"))})!=1)throw new IllegalArgumentException("Person no longer exists");
        } catch(android.database.sqlite.SQLiteConstraintException duplicate) {
            throw new IllegalArgumentException("This person is already in your list");
        }
    }

    static void deletePerson(SQLiteDatabase db,Object personId) {
        String key=""+id(personId);
        if(db.delete("people","id=? AND NOT EXISTS(SELECT 1 FROM money_moves WHERE person_id=people.id)",new String[]{key})!=1)
            throw new IllegalArgumentException("Delete this person's entries first");
    }

    /** Records the whole remaining balance as paid, in whichever direction is open. */
    static void settle(SQLiteDatabase db,Object personId) {
        long id=id(personId),now=System.currentTimeMillis();
        List<Map<String,Object>> found=Ledger.rows(db,"SELECT "+BALANCE+" AS balance FROM people WHERE id=?",""+id);
        long balance=found.isEmpty()?0:((Number)found.get(0).get("balance")).longValue();
        if(balance==0)throw new IllegalArgumentException("Nothing is left to pay");
        ContentValues move=new ContentValues();
        move.put("kind",balance>0?"received":"repaid");
        move.put("amount",Math.abs(balance));
        move.put("person_id",id);
        move.put("name","");
        move.put("note","Fully paid");
        move.put("source","Manual");
        move.put("time",now);
        move.put("eventAt",now);
        db.insertOrThrow("money_moves",null,move);
    }
}
