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
 private static final Pattern KOTAK_UPI = Pattern.compile(
   "^Sent Rs\\.\\s*([\\d,]+(?:\\.\\d{1,2})?) from Kotak Bank AC X+\\d+ to "
   + "([\\w.\\-]+@[\\w.\\-]+) on (\\d{2}-\\d{2}-\\d{2})\\.\\s*UPI Ref (\\d{12})"
   + "\\.?(?:\\s+Not you,?\\s+https?://\\S+)?$", Pattern.CASE_INSENSITIVE);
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
  Matcher match = KOTAK_UPI.matcher(body.trim().replaceAll("\\s+", " "));
  if (!match.matches()) return parse(body);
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
 static Rules parse(String s){
  s=s.replaceAll("\\s+"," ").trim();
  if(s.matches("(?i).*(otp|one.time|verification code|declin|fail|pending|request|refund|revers|unsuccess|credited|scheduled|will be|autopay mandate|due date|collect request|processing|not paid|not debited).*"))return null;
  if(!s.matches("(?i).*\\b(debited|spent|paid|sent|payment successful|payment of .+ successful)\\b.*"))return null;
  String a=find("(?:₹|\\bINR|\\bRs\\.?) *([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9.]\\d)",s);
  Rules r=new Rules();
  try{r.amount=new java.math.BigDecimal(a.replace(",","")).movePointRight(2).longValueExact();}
  catch(Exception e){return null;}
  if(r.amount<=0)return null;
  r.ref=find("\\b(?:UPI(?: *Ref(?:erence)?)?|UTR|RRN|Ref(?:erence)?)(?: *No\\.?)?[: #/-]+([0-9]{10,22})\\b",s);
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
