package de.schleimos.tv;

import java.util.*;
import org.json.*;
import static de.schleimos.tv.Launcher.*;

/** Native settings, shortcuts and phone/backup confirmations. */
final class Panels {
    private final Launcher ui;
    private final Home.Bridge bridge;
    private final Deque<String> stack=new ArrayDeque<>();
    private final Deque<Integer> cursors=new ArrayDeque<>();
    private JSONObject schema,info;
    private String mode="",filter="",heading="",hint="",description="",digits="";
    private JSONArray rows;
    private int pos;
    private boolean polling,cursorOnly;
    private String pairUrl="";
    private String[] terms;
    private static String normalize(String text){
        return java.text.Normalizer.normalize(text.toLowerCase(Locale.GERMAN).replace("ß","ss"),
            java.text.Normalizer.Form.NFD).replaceAll("[^a-z0-9]","");
    }
    private void setFilter(String text){
        filter=text.substring(0,Math.min(40,text.length()));pos=0;
    }
    private void filterDialog(){
        android.widget.EditText field=new android.widget.EditText(ui.host);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        field.setText(filter);field.setSingleLine(true);field.setSelection(filter.length());
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(ui.host)
            .setTitle("Einstellungen durchsuchen").setView(field)
            .setPositiveButton("Suchen",(d,w)->{setFilter(field.getText().toString());ui.render();})
            .setNegativeButton("Zurück",null).create();
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();field.requestFocus();
    }
    Panels(Launcher ui){this.ui=ui;bridge=ui.bridge;}
    boolean localOnly(){
        return Arrays.asList("privacy","clear","clearRecent","backup","import","confirm","importing").contains(mode);
    }
    boolean active(){return !mode.isEmpty();}
    void pause(){if(mode.equals("import")||mode.equals("confirm")){digits="";close();}}
    void close(){
        if(mode.equals("pair"))bridge.remote("cancel");
        if(mode.equals("backup")||mode.equals("import")||mode.equals("confirm"))bridge.safety("cancel");
        stack.clear();cursors.clear();filter=digits=mode="";polling=cursorOnly=false;
    }
    void tick(){if(polling&&active())render();}
    boolean polling(){return polling&&active();}
    /** The quick menu floats above the page it belongs to. */
    boolean overlay(){return mode.equals("quick");}
    String place(){return mode;}
    int depth(){return stack.size();}
    void settings(){
        if(schema==null)try(Scanner scanner=new Scanner(ui.host.getAssets().open("settings.json"),"UTF-8")){
            schema=parse(scanner.useDelimiter("\\A").next());
        }catch(Exception e){ui.toast("Einstellungen nicht verfügbar");return;}
        info=parse(bridge.deviceInfo());mode="grid";pos=0;
    }
    void restore(){
        if(mode.equals("import")||mode.equals("confirm")||mode.equals("importing"))return;
        if(mode.equals("pair"))bridge.remote("cancel");
        stack.clear();cursors.clear();digits="";mode="import";pos=0;ui.render();
    }
    private void enter(String next){stack.push(mode);cursors.push(pos);mode=next;pos=0;}
    private void back(){
        if(mode.equals("pair"))bridge.remote("cancel");
        if(mode.equals("backup"))bridge.safety("cancel");
        if(mode.equals("import")){close();return;}
        if(stack.isEmpty()){close();return;}
        mode=stack.pop();pos=cursors.pop();
    }
    private void row(String name,String action,String value){
        rows.put(obj("label",name,"action",action,"value",value));
    }
    void quick(String title,boolean seen,boolean saved){
        mode="quick";heading=title;pos=0;rows=new JSONArray();
        String[] options={seen?"Gesehen-Markierung entfernen":"Als gesehen markieren",saved?"Von der Merkliste entfernen":"Auf die Merkliste","Direkt öffnen","Details","Trailer","Schließen"};
        for(String name:options)row(name,"","");
    }
    private boolean enabled(String key){return ui.cfg.optBoolean(key,Arrays.asList("sound","clicks","boot","mascot").contains(key));}
    private String value(String action){
        switch(action){
            case "profiles":
                String profile=ui.cfg.optString("profile","balanced");
                return profile.isEmpty()?"Balanced":Character.toUpperCase(profile.charAt(0))+profile.substring(1);
            case "sound":return enabled("clicks")?"An":"Aus";
            case "startupSound":return enabled("sound")?"An":"Aus";
            case "motion":return named(ui.motionStyle(),Motion.STYLES,"Adaptiv","Flüssig","Schnell","Aus");
            case "preload":return named(ui.cfg.optString("preload","auto"),Prefetch.MODES,"Automatisch","Sparsam","Erweitert");
            case "lite":case "contrast":case "boot":case "mascot":return enabled(action)?"An":"Aus";
            case "ambient":int delay=ui.cfg.optInt("delay",2);return delay==0?"Aus":delay+" Min.";
            case "cinema":return "off".equals(ui.cfg.optString("cinema"))?"Aus":"still".equals(ui.cfg.optString("cinema"))?"Standbild":"Szenen";
            case "returnHome":return info.optString("returnHome").equals("on")?"An":"Aus";
            default:return action.startsWith("profile:")?(action.substring(8).equals(ui.cfg.optString("profile","balanced"))?"Aktiv":""):"›";
        }
    }
    private static String named(String value,String[] ids,String... names){
        return names[Math.max(0,Arrays.asList(ids).indexOf(value))];
    }
    private static String turn(String value,String[] ids,int key){
        int at=Math.max(0,Arrays.asList(ids).indexOf(value));
        return ids[Math.floorMod(at+(key==21?-1:1),ids.length)];
    }
    private void add(String label,String id){row(label,id,value(id));}
    private void list(){
        hint="OK   Auswählen          ↩   Zurück";description="";
        polling=false;pairUrl="";
        if(mode.equals("quick"))return;
        rows=new JSONArray();
        switch(mode){
            case "grid":
                heading=filter.isEmpty()?"Einstellungen durchsuchen":filter;
                JSONArray cats=schema.optJSONArray("categories");
                if(terms==null){
                    terms=new String[cats.length()];
                    for(int i=0;i<terms.length;i++)terms[i]=normalize(cats.optJSONArray(i).toString());
                }
                String query=normalize(filter);
                for(int i=0;i<cats.length();i++){
                    JSONArray item=cats.optJSONArray(i);
                    if(terms[i].contains(query))
                        rows.put(obj("id",i,"label",item.optString(0)));
                }
                if(rows.length()==0){pos=-1;heading="Keine Treffer für „"+filter+"“ · OK zum Ändern";}
                return;
            case "13":
                heading="SchleimOS";
                row("Meine Dienste","services",ui.services.length()==0?"Alle":""+ui.services.length());
                add("Handy verbinden","remote");add("Bildschirmschoner","ambient");add("Schoner starten","idle");
                add("Klicktöne","sound");add("Startklang","startupSound");add("Animationsstil","motion");add("Vorladen","preload");
                add("Cinematic Preview","cinema");add("Schleim-Maskottchen","mascot");add("Datensparmodus","lite");
                add("Bei Stick-Neustart öffnen","boot");add("Amazon-Startseite","amazon");add("Leistungsprofil","profiles");
                break;
            case "14":
                heading="Datenschutz & Backup";add("Datenschutz-Dashboard","privacy");add("Datensparmodus","lite");
                add("Handy verbinden","remote");add("Sicherung & Updates","backup");break;
            case "3":case "apps":
                heading="Apps";hint="OK   Sichtbarkeit          ← →   Reihenfolge";
                for(JSONObject app:ui.all){
                    String id=app.optString("id");
                    rows.put(obj("label",app.optString("name"),"id",id,"action","toggleApp",
                        "value",find(array(ui.cfg,"hidden"),id)<0?"An":"Aus"));
                }
                row("Apps verwalten · Fire OS","manage","›");break;
            case "privacy":{
                JSONObject s=parse(bridge.safety("stats"));heading="Datenschutz-Dashboard";
                description="Bildanfragen   "+s.optString("requests")+"\nCache-Treffer   "+s.optString("hits")+"\nGeladen   "+s.optLong("networkBytes")/1048576+" MiB\nBildspeicher   "+s.optLong("imageBytes")/1048576+" MiB\nKatalog   "+s.optLong("catalogBytes")/1024+" KiB\nSuchanfragen   "+s.optString("searches")+"\nTrailer   "+s.optString("trailers");
                description+="\nKatalogtreffer   "+s.optLong("catalogHits")+" / "+s.optLong("catalogRequests");
                add("Datensparmodus","lite");add("Cache leeren","clear");add("Verlauf löschen","clearRecent");add("Aktualisieren","refresh");break;
            }
            case "clear":heading="Cache leeren?";description="Bilder und Katalogdaten müssen anschließend neu geladen werden.";
                add("Abbrechen","back");add("Cache leeren","erase");break;
            case "clearRecent":
                heading="Verlauf löschen?";
                description="Entfernt die zuletzt geöffneten Filmdetails auf diesem Stick. Merkliste und Bewertungen bleiben erhalten.";
                add("Abbrechen","back");add("Verlauf löschen","eraseRecent");break;
            case "pair":{
                polling=true;heading="Handy verbinden";JSONObject s=parse(bridge.remote("status"));
                if(!s.optString("pin").isEmpty()&&!s.optBoolean("paired"))pairUrl=s.optString("url");
                description=s.optBoolean("paired")?"Handy verbunden":s.optString("pin").isEmpty()?"Kopplung abgelaufen":"Im selben WLAN öffnen\n\n"+s.optString("url")+"\n\nPIN   "+s.optString("pin");
                add(s.optBoolean("paired")?"Verbindung trennen":"Neue PIN",s.optBoolean("paired")?"stop":"pair");add("Schließen","back");break;
            }
            case "backup":{
                polling=true;heading="Sicherung & Updates";
                JSONObject s=parse(bridge.safety("stats"));
                if(!s.optBoolean("paired")){description="Verbinde dein Handy, um eine Sicherung zu übertragen oder ein Update zu prüfen.";add("Handy verbinden","remote");}
                else if("idle".equals(s.optString("state"))||"error".equals(s.optString("state"))){
                    description=s.optString("error")+"\nÜber dein verbundenes Handy kannst du eine Sicherung hochladen oder eine APK prüfen.";
                    add("Sicherung erstellen","export");
                }else if("ready".equals(s.optString("state"))){
                    description="Code der Sicherung\n"+s.optString("code").replaceAll("(.{6})","$1 ")+"\n\nLade die Datei über dein Handy herunter. Bewahre den Code getrennt auf. Er verschwindet beim Schließen.";
                }else description="Die Sicherung wird vorbereitet.";
                add("Schließen","back");break;
            }
            case "import":
                heading="Code eingeben";description="Gib die 24 Ziffern deiner Sicherung ein.\n\n"+digits.replaceAll("(.{6})","$1 ");
                for(int i=0;i<10;i++)row(""+i,"digit","");add("Löschen","delete");add("Weiter","continue");break;
            case "confirm":heading="Daten ersetzen?";
                description="Die Sicherung ersetzt deine Einstellungen und persönliche Mediathek. Fahre nur fort, wenn du diese Datei selbst ausgewählt hast.";
                add("Zurück zur Eingabe","back");add("Wiederherstellen","restore");break;
            case "importing":
                polling=true;heading="Wiederherstellung";
                JSONObject status=parse(bridge.safety("stats"));
                description=status.optString("error");
                if("importing".equals(status.optString("state")))description="Die Sicherung wird geprüft.";
                else{
                    polling=false;
                    if(description.isEmpty())description="Vorgang beendet. Bei abgelaufener Sitzung lade die Sicherung erneut hoch.";
                    add("Schließen","back");
                }
                break;
            default:
                JSONObject model=schema.optJSONObject(mode);
                if(model==null){heading="Einstellungen";add("Zurück","back");break;}
                heading=model.optString("title");
                JSONArray entries=model.optJSONArray("rows");
                for(int i=0;i<entries.length();i++){
                    JSONObject r=parse(entries.optJSONObject(i).toString());
                    String action=r.optString("action");
                    if(action.equals("returnHome")&&!info.has("returnHome"))continue;
                    if(action.equals("lite"))put(r,"description","Lädt kleinere Bilder und reduziert das Vorladen.");
                    if(action.equals("profile:performance"))put(r,"description","Direkte Wechsel mit weniger Animationen und scharfen Postern.");
                    if(r.has("action"))put(r,"value",value(action));
                    else if("profiles".equals(r.optString("page")))put(r,"value",value("profiles"));
                    else if(r.optString("value").startsWith("$"))put(r,"value",info.optString(r.optString("value").substring(1),"Nicht verfügbar"));
                    else if(r.has("page")&&!r.has("value"))put(r,"value","›");
                    rows.put(r);
                }
        }
    }
    void render(){render(Transition.NONE);}
    void render(int kind){
        // A D-pad move changes only the cursor. Keep polling dynamic dialogs.
        if(!cursorOnly||polling)list();
        cursorOnly=false;
        if(pos>=rows.length())pos=limit(pos,rows.length());
        JSONObject row=rows.optJSONObject(pos);
        String copy=row!=null&&description.isEmpty()?row.optString("description"):description;
        JSONObject m=obj("mode","panel","scene",ui.cfg.optInt("scene"),"heading",heading,"rows",rows,"hint",hint,
            "description",copy,"url",pairUrl,"selected",pos,"grid",mode.equals("grid"),"quick",overlay());
        if(overlay())ui.page.dialog(m);else ui.page.display(m,ui.cfg.optBoolean("contrast"),kind);
        ui.page.setContentDescription(heading+" "+(row==null?"":row.optString("label")+" "+row.optString("value")));
    }
    void tap(float x,float y){
        if(mode.equals("grid")){
            if(x<70||x>=1210||y<35)return;
            if(y<110)pos=-1;
            else{
                if(y<126||(y-126)%166>=154||(x-70)%230>=218)return;
                int hit=(int)((y-126)/166)*5+(int)((x-70)/230);
                if(hit>=rows.length())return;
                pos=hit;
            }
        }else{
            boolean quick=mode.equals("quick");
            if(x<(quick?383:630)||x>=(quick?897:1192)||y<126||y>=606||(y-126)%60>=55)return;
            int hit=Math.max(0,pos-7)+(int)((y-126)/60);
            if(hit>=rows.length())return;
            pos=hit;
        }
        input(23,null);
    }
    void input(int k,String text){
        if(mode.equals("importing")&&rows.length()==0)return;
        if(k==4||k==82||k==104){back();return;}
        if(mode.equals("grid")){
            if(text!=null){setFilter((k==100?"":filter)+text);return;}
            if(k==67&&!filter.isEmpty())setFilter(filter.substring(0,filter.length()-1));
            if(k>=19&&k<=22&&rows.length()>0){
                pos=pos<0?k==20?0:-1:GridNavigation.next(pos,rows.length(),k);
                cursorOnly=true;
            }
            if(k==23){
                if(pos<0||rows.length()==0)filterDialog();
                else enter(rows.optJSONObject(pos).optString("id"));
            }
            return;
        }
        if(mode.equals("import")&&text!=null){
            digits+=text.replaceAll("[^0-9]","");digits=digits.substring(0,Math.min(24,digits.length()));return;
        }
        if(mode.equals("import")&&k==67){if(!digits.isEmpty())digits=digits.substring(0,digits.length()-1);return;}
        if(rows.length()==0)return;
        if(k==19||k==20){pos=(pos+rows.length()+(k==19?-1:1))%rows.length();cursorOnly=true;return;}
        if(k!=23&&k!=21&&k!=22)return;
        if(mode.equals("quick")){if(k==23){int id=pos;close();ui.quickAction(id);}return;}
        JSONObject row=rows.optJSONObject(pos);
        String action=row.optString("action");
        if(k!=23&&!Arrays.asList("ambient","cinema","toggleApp","motion","preload").contains(action))return;
        if(row.has("page")){enter(row.optString("page"));return;}
        if(row.has("leaf")){bridge.openSetting(row.optString("leaf"));return;}
        switch(action){
            case "toggleApp":{
                if(pos>=ui.all.size()||!row.optString("id").equals(ui.all.get(pos).optString("id")))return;
                if(k==23){
                    JSONArray hidden=array(ui.cfg,"hidden");String id=ui.all.get(pos).optString("id");
                    int i=find(hidden,id);if(i<0)hidden.put(id);else hidden.remove(i);
                }else{
                    int target=limit(pos+(k==21?-1:1),ui.all.size());Collections.swap(ui.all,pos,target);pos=target;
                    JSONArray order=new JSONArray();for(JSONObject app:ui.all)order.put(app.optString("id"));put(ui.cfg,"order",order);
                }
                ui.saveConfig();ui.rebuild();return;
            }
            case "manage":bridge.openSetting("apps");return;
            case "apps":case "privacy":case "profiles":case "clear":case "clearRecent":case "backup":enter(action);return;
            case "eraseRecent":ui.clearRecent();back();return;
            case "erase":bridge.safety("clear");back();return;
            case "remote":bridge.remote("pair");enter("pair");return;
            case "pair":bridge.remote("pair");return;
            case "stop":bridge.remote("stop");back();return;
            case "export":bridge.safety("export");return;
            case "digit":if(digits.length()<24)digits+=pos;return;
            case "delete":if(!digits.isEmpty())digits=digits.substring(0,digits.length()-1);return;
            case "continue":if(digits.length()==24)enter("confirm");else ui.toast("Der Code muss 24 Ziffern haben.");return;
            case "restore":bridge.safety("import:"+digits);digits="";mode="importing";stack.clear();cursors.clear();return;
            case "back":back();return;
            case "refresh":info=parse(bridge.deviceInfo());return;
            case "services":close();ui.shelf(6,true);return;
            case "cast":close();ui.cast();return;
            case "amazon":bridge.amazonHome();return;
            case "idle":close();ui.saver();return;
            case "returnHome":bridge.toggleHomeReturn();info=parse(bridge.deviceInfo());return;
            case "ambient":List<Integer> delays=Arrays.asList(0,2,5,10,15);
                put(ui.cfg,"delay",delays.get((delays.indexOf(ui.cfg.optInt("delay",2))+(k==21?4:1))%5));break;
            case "cinema":List<String> styles=Arrays.asList("scenes","still","off");
                put(ui.cfg,"cinema",styles.get((styles.indexOf(ui.cfg.optString("cinema","scenes"))+(k==21?2:1))%3));break;
            case "motion":ui.motionStyle(turn(ui.motionStyle(),Motion.STYLES,k));break;
            case "preload":put(ui.cfg,"preload",turn(ui.cfg.optString("preload","auto"),Prefetch.MODES,k));break;
            case "sound":case "startupSound":case "lite":case "contrast":case "boot":case "mascot":
                String field=action.equals("sound")?"clicks":action.equals("startupSound")?"sound":action;
                put(ui.cfg,field,!enabled(field));break;
            default:if(action.startsWith("profile:"))put(ui.cfg,"profile",action.substring(8));else return;
        }
        ui.saveConfig();
    }
}
