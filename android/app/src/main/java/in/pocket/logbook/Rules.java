package in.pocket.logbook;
import java.util.*;
import java.util.regex.*;
class Rules {
 static final String KOTAK_SENDER = "JM-KOTAKB-S";

 static final Set<String> SENDERS = Collections.unmodifiableSet(new TreeSet<>(Arrays.asList(
   "JM-KOTAKB-S", "JD-KOTAKB-S", "JX-KOTAKB-S", "JK-KOTAKB-S", "AX-KOTAKB-S", "TM-KOTAKB-S", "VM-KOTAKB-S", "AD-KOTAKB-S", "VK-KOTAKB-S", "VA-KOTAKB-S", "TX-KOTAKB-S",
   "JK-KOTAKB-T", "JD-KOTAKB-T", "AD-KOTAKB-T", "VK-KOTAKB-T", "VM-KOTAKB-T",
   "JD-KOTAKD-S", "JM-KOTAKD-S", "JX-KOTAKD-S", "JK-KOTAKD-S", "VM-KOTAKD-S",
   "JM-KOTAKN-S", "JK-KOTAKN-S", "JX-KOTAKN-S",
   "JM-KOTAKU-S",
   "JX-KOTAKS-S",
   "VK-KTKINV-S")));

 static boolean accepts(String saved, String sender) {
  boolean enabled = KOTAK_SENDER.equals(saved) || "KOTAKB".equals(saved);
  return enabled && sender != null && SENDERS.contains(sender.trim().toUpperCase(Locale.ROOT));
 }
 static String find(String regex,String s){
  Matcher m=Pattern.compile(regex,Pattern.CASE_INSENSITIVE).matcher(s);
  return m.find()?m.group(1):"";
 }
 long amount; String merchant,ref;
 String bankDate;
 boolean incoming; // true = money received, false = money spent
 private static final Pattern KOTAK_UPI = Pattern.compile(
   "^Sent Rs\\.\\s*([\\d,]+(?:\\.\\d{1,2})?) from Kotak Bank AC X+\\d+ to "
   + "([\\w.\\-]+@[\\w.\\-]+) on (\\d{2}-\\d{2}-\\d{2})\\.\\s*UPI Ref (\\d{12})"
   + "\\.?(?:\\s+Not you,?\\s+https?://\\S+)?$", Pattern.CASE_INSENSITIVE);
 // Kotak/Kotak811 debit notice (from Dec 2026). The refund sentence is a standard footer, not a failure.
 private static final Pattern KOTAK_DEBIT = Pattern.compile(
   "^Rs\\.?\\s*([\\d,]+(?:\\.\\d{1,2})?) debited from Kotak\\w* (?:Bank )?a/?c X*\\d+\\."
   + "(?:\\s*If this payment fails, amount will be refunded in [\\d-]+ (?:working )?days\\.?)?\\s*-\\s*Kotak\\.?$", Pattern.CASE_INSENSITIVE);
 // Kotak "Sent" notice with a payee name and a dd-MMM-yy or dd-MM-yy date.
 private static final Pattern KOTAK_SENT = Pattern.compile(
   "^Sent Rs\\.?\\s*([\\d,]+(?:\\.\\d{1,2})?) from (?:Kotak\\w* )?(?:Bank )?(?:a/?c )?X*\\d+ to (.+?) on "
   + "(\\d{2}-(?:\\d{2}|[a-z]{3})-\\d{2})\\.\\s*UPI ref(?: no\\.?)?[: ]*(\\d{12})\\b.*$", Pattern.CASE_INSENSITIVE);
 private static final java.time.format.DateTimeFormatter KOTAK_DATE = new java.time.format.DateTimeFormatterBuilder()
   .parseCaseInsensitive().appendPattern("[dd-MM-uu][dd-MMM-uu]").toFormatter(Locale.ENGLISH)
   .withResolverStyle(java.time.format.ResolverStyle.STRICT);
 // Kotak credit notices. The payer name comes either after or before the account.
 private static final String KOTAK_CREDIT_END = " on (\\d{2}-(?:\\d{2}|[a-z]{3})-\\d{2})\\.?\\s*UPI ref(?: no\\.?)?[: ]*(\\d{12})\\b.*$";
 private static final Pattern[] KOTAK_RECEIVED = {
   Pattern.compile("^Received Rs\\.?\\s*([\\d,]+(?:\\.\\d{1,2})?) in your Kotak\\w* (?:Bank )?a/?c X*\\d+ from (.+?)" + KOTAK_CREDIT_END, Pattern.CASE_INSENSITIVE),
   Pattern.compile("^Received Rs\\.?\\s*([\\d,]+(?:\\.\\d{1,2})?) from (.+?) in your Kotak\\w* (?:Bank )?a/?c X*\\d+" + KOTAK_CREDIT_END, Pattern.CASE_INSENSITIVE)};

 // Who received the money decides the direction: "X paid you" is a credit although it says "paid".
 private static final String MONEY = "(?:₹|\\bINR|\\bRs\\.?) ?[0-9][0-9,]*(?:\\.[0-9]{1,2})?";
 private static final Pattern OUTGOING = Pattern.compile(
   "\\b(?:debited|spent)\\b|\\byou(?:['’]ve| have)? (?:successfully )?(?:paid|sent|transferred)\\b|\\bfrom you\\b"
   + "|\\bwe(?:['’]ve| have)? received\\b|\\breceived (?:your )?payment\\b", Pattern.CASE_INSENSITIVE);
 private static final Pattern INCOMING = Pattern.compile(
   "\\b(?:paid|sent|transferred) you\\b"
   + "|\\b(?:paid|sent|transferred)(?: " + MONEY + ")? to you(?= (?:by|from|via|on|in|using)\\b|[.,!]|$)"
   + "|(?:^|[.!:] ?|\\byou(?:['’]ve| have)? )received " + MONEY
   + "|\\breceived " + MONEY + " (?:\\w+ )?from\\b"
   + "|" + MONEY + " (?:was |is |has been )?received\\b(?! (?:by|at)\\b)"
   + "|\\b(?:money|payment|amount) received\\b(?! (?:by|at)\\b)"
   + "|\\bcredited (?:back )?(?:to|in|into) (?:your|you|kotak|a/?c|account|wallet)\\b"
   + "|\\b(?:a/?c|account|card|wallet)\\b[^.]{0,40} credited (?:with|by)\\b"
   + "|" + MONEY + " (?:is |was |has been )?credited(?= (?:by|from|via|on)\\b|[.,!]|$)", Pattern.CASE_INSENSITIVE);
 private static final Pattern NOT_A_CREDIT = Pattern.compile(
   "\\b(?:otp|one.time|verification code|request(?:ed|s)?|pending|scheduled|will be|can be|may be|to be credited|processing|unsuccessful|declined"
   + "|not (?:been )?(?:received|credited)|loan|offers?|vouchers?|coupons?|eligible|scratch|win|due|beneficiary|up ?to|towards)\\b"
   + "|\\bpayment of .* credited to your (?:credit )?card\\b", Pattern.CASE_INSENSITIVE);
 private static final Pattern REFUND = Pattern.compile("\\b(?:refund(?:ed)?|revers(?:al|ed))\\b", Pattern.CASE_INSENSITIVE);
 private static final Pattern FAILED = Pattern.compile("\\bfail(?:s|ed|ure)?\\b", Pattern.CASE_INSENSITIVE);
 private static final String NAME_END = "(?= +(?:via|on|in|to|using|ref|upi|for|at|with)\\b| +- ?|[.,;!]|$)";

 Long transactionTime;
 private static final Pattern DATED_TIME = Pattern.compile(
   "\\b(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4}|\\d{2})[, ]+(?:at )?(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?:\\s*(AM|PM))?\\b", Pattern.CASE_INSENSITIVE);

 private static final Pattern SUPER_CARD = Pattern.compile(
   "^Dear [^,]+, your SuperCard [X*0-9]+ debited for INR ([0-9,]+(?:\\.\\d{1,2})?) on "
   + "(\\d{1,2} [a-z]{3}) (\\d{1,2}:\\d{2} [AP]M) for UPI\\s*-\\s*(\\d{12})"
   + "\\.(?: To dispute call [0-9+ -]+)?\\s*-\\s*Utkarsh SFBL[.]?$", Pattern.CASE_INSENSITIVE);
 private static final java.time.format.DateTimeFormatter SUPER_DATE = new java.time.format.DateTimeFormatterBuilder()
   .parseCaseInsensitive().appendPattern("d MMM uuuu h:mm a").toFormatter(Locale.ENGLISH)
   .withResolverStyle(java.time.format.ResolverStyle.STRICT);

 static Rules parseSms(String body) {
  return parseSms(body,System.currentTimeMillis());
 }
 static Rules parseSms(String body,long messageTime) {
  Matcher card=SUPER_CARD.matcher(body.trim().replaceAll("\\s+"," "));
  if(card.matches()){
   Rules result=new Rules();
   result.merchant="";
   result.ref=card.group(4);
   try{
    result.amount=new java.math.BigDecimal(card.group(1).replace(",","")).movePointRight(2).longValueExact();
   }catch(ArithmeticException|NumberFormatException invalid){return null;}
   if(result.amount<=0)return null;
   if(messageTime>0){
    java.time.ZoneId india=java.time.ZoneId.of("Asia/Kolkata");
    java.time.LocalDate received=java.time.Instant.ofEpochMilli(messageTime).atZone(india).toLocalDate();
    for(int year=received.getYear();year>=received.getYear()-1;year--){
     try{
      java.time.LocalDateTime time=java.time.LocalDateTime.parse(card.group(2)+" "+year+" "+card.group(3),SUPER_DATE);
      if(time.toLocalDate().isAfter(received))continue;
      result.bankDate=time.toLocalDate().toString();
      result.transactionTime=time.atZone(india).toInstant().toEpochMilli();
      break;
     }catch(java.time.DateTimeException invalid){ /* Try the previous year, including leap days. */ }
    }
   }
   return result;
  }
  Matcher stamp = DATED_TIME.matcher(body);
  if (!stamp.find()) return parsePayment(body);
  String dateOnly = body.substring(stamp.start(1),stamp.end(3));
  Rules result = parsePayment(body.substring(0,stamp.start())+dateOnly+body.substring(stamp.end()));
  if (result == null) return null;
  try {
   int year = Integer.parseInt(stamp.group(3));
   if (stamp.group(3).length()==2) year+=2000;
   java.time.LocalDate date = java.time.LocalDate.of(year,Integer.parseInt(stamp.group(2)),Integer.parseInt(stamp.group(1)));
   int hour = Integer.parseInt(stamp.group(4));
   if(stamp.group(7)!=null){
    if(hour<1 || hour>12) return result;
    hour = hour%12 + ("PM".equalsIgnoreCase(stamp.group(7))?12:0);
   }
   int seconds=stamp.group(6)==null?0:Integer.parseInt(stamp.group(6));
   result.transactionTime=date.atTime(hour,Integer.parseInt(stamp.group(5)),seconds)
     .atZone(java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
   result.bankDate=date.toString();
  } catch(java.time.DateTimeException invalid) { /* Use the SMS timestamp instead. */ }
  return result;
 }
 private static Rules parsePayment(String body) {
  String text = body.trim().replaceAll("\\s+", " ");
  Matcher debit = KOTAK_DEBIT.matcher(text);
  if (debit.matches()) {
   Rules result = new Rules();
   result.merchant = "";
   result.ref = "";
   try { result.amount = new java.math.BigDecimal(debit.group(1).replace(",", "")).movePointRight(2).longValueExact(); }
   catch (ArithmeticException | NumberFormatException invalid) { return null; }
   return result.amount > 0 ? result : null;
  }
  Matcher sent = KOTAK_SENT.matcher(text);
  if (sent.matches()) {
   try {
    Rules result = new Rules();
    result.amount = new java.math.BigDecimal(sent.group(1).replace(",", "")).movePointRight(2).longValueExact();
    result.merchant = sent.group(2).trim();
    result.bankDate = java.time.LocalDate.parse(sent.group(3), KOTAK_DATE).toString();
    result.ref = sent.group(4);
    return result.amount > 0 ? result : null;
   } catch (ArithmeticException | NumberFormatException | java.time.DateTimeException invalid) {
    return null;
   }
  }
  for (Pattern format : KOTAK_RECEIVED) {
   Matcher credit = format.matcher(text);
   if (!credit.matches()) continue;
   try {
    Rules result = new Rules();
    result.incoming = true;
    result.amount = new java.math.BigDecimal(credit.group(1).replace(",", "")).movePointRight(2).longValueExact();
    result.merchant = credit.group(2).trim();
    result.bankDate = java.time.LocalDate.parse(credit.group(3), KOTAK_DATE).toString();
    result.ref = credit.group(4);
    return result.amount > 0 ? result : null;
   } catch (ArithmeticException | NumberFormatException | java.time.DateTimeException invalid) {
    return null;
   }
  }
  Matcher match = KOTAK_UPI.matcher(text);
  if (!match.matches()) return parseAlert(body);
  try {
   Rules result = new Rules();
   result.amount = new java.math.BigDecimal(match.group(1).replace(",", "")).movePointRight(2).longValueExact();
   result.merchant = match.group(2);
   result.bankDate = java.time.LocalDate.parse(match.group(3),
       java.time.format.DateTimeFormatter.ofPattern("dd-MM-uu", Locale.ROOT)
       .withResolverStyle(java.time.format.ResolverStyle.STRICT)).toString();
   result.ref = match.group(4);
   return result.amount > 0 ? result : null;
  } catch (ArithmeticException | NumberFormatException | java.time.DateTimeException invalid) {
   return null;
  }
 }
 // A payment in either direction. parse() covers money spent, parseCredit() money received.
 static Rules parseAlert(String s){
  Rules credit=parseCredit(s);
  return credit!=null?credit:parse(s);
 }
 static boolean isIncoming(String s){
  return !OUTGOING.matcher(s).find() && INCOMING.matcher(s).find();
 }
 static Rules parseCredit(String s){
  s=s.replaceAll("\\s+"," ").trim();
  if(!isIncoming(s)||NOT_A_CREDIT.matcher(s).find())return null;
  boolean refund=REFUND.matcher(s).find();
  if(!refund && FAILED.matcher(s).find())return null;
  Rules r=new Rules();
  r.incoming=true;
  try{r.amount=new java.math.BigDecimal(find(AMOUNT,s).replace(",","")).movePointRight(2).longValueExact();}
  catch(ArithmeticException|NumberFormatException invalid){return null;}
  if(r.amount<=0)return null;
  r.ref=find(REFERENCE,s);
  String name=find("\\b(?:from|sent by|paid by|credited by) +([\\p{L}0-9][\\p{L}0-9@._ &-]{0,49}?)"+NAME_END,s);
  if(name.isEmpty()){
   name=find("^(.{1,60}?) (?:has |have |just )?(?:paid|sent|transferred) (?:you\\b|"+MONEY+" to you\\b)",s);
   name=name.replaceFirst("(?i)^(?:(?:google pay|gpay|phonepe|paytm|kotak(?:811)?|(?:money|payment) received)[ :!.-]+)+","");
  }
  name=name.trim();
  if(name.matches("(?i)(?:your|an?|the|a/?c|account)\\b.*") || name.matches("(?i)(?:₹|INR|Rs\\b).*"))name="";
  r.merchant=name.isEmpty()&&refund?"Refund":name;
  return r;
 }
 private static List<String> words(String name){
  List<String> result=new ArrayList<>();
  if(name!=null)for(String word:name.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+"))
   if(!word.isEmpty()&&!word.matches("mr|mrs|ms|dr|shri|smt"))result.add(word);
  return result;
 }
 // 3 = same name, 2 = one name contains the other ("Vaibhav" and "VAIBHAV SHARMA"), 1 = same first name, 0 = different
 static int nameMatch(String a,String b){
  List<String> x=words(a),y=words(b);
  if(x.isEmpty()||y.isEmpty())return 0;
  if(x.equals(y))return 3;
  if(x.containsAll(y)||y.containsAll(x))return 2;
  return x.get(0).length()>2&&x.get(0).equals(y.get(0))?1:0;
 }
 private static final String AMOUNT="(?:₹|\\bINR|\\bRs\\.?) *([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9.]\\d)";
 private static final String REFERENCE="\\b(?:UPI(?: *Ref(?:erence)?)?|UTR|RRN|Ref(?:erence)?)(?: *No\\.?)?[: #/-]+([0-9]{10,22})\\b";
 static Rules parse(String s){
  s=s.replaceAll("\\s+"," ").trim();
  if(isIncoming(s))return null;
  if(s.matches("(?i).*(otp|one.time|verification code|declin|fail|pending|request|refund|revers|unsuccess|credited|scheduled|will be|autopay mandate|due date|collect request|processing|not paid|not debited).*"))return null;
  if(!s.matches("(?i).*\\b(debited|spent|paid|sent|payment successful|payment of .+ successful)\\b.*"))return null;
  String a=find(AMOUNT,s);
  Rules r=new Rules();
  try{r.amount=new java.math.BigDecimal(a.replace(",","")).movePointRight(2).longValueExact();}
  catch(Exception e){return null;}
  if(r.amount<=0)return null;
  r.ref=find(REFERENCE,s);
  r.merchant=find("\\b(?:to|towards|at) +([\\p{L}][\\p{L}0-9@._ &-]{0,49}?)(?= +(?:via|on|from|using|ref|upi|avl|at|for|utr)\\b|[.,;]|$)",s).trim();
  if(r.merchant.matches("(?i)(report|block|dispute|know|stop).*"))r.merchant="";
  return r;
 }
 // 2 = duplicate, 1 = possible duplicate, 0 = separate
 int match(String oldRef,String name,long gap,boolean differentSource){
  if(!ref.isEmpty()&&!oldRef.isEmpty())return ref.equals(oldRef)?2:0;
  if(gap>300000)return 0;
  if(differentSource && gap<=90000 && !merchant.isEmpty() && merchant.equalsIgnoreCase(name))return 2;
  return 1;
 }
}
