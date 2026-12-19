package de.schleimos.tv;

import android.os.SystemClock;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;
import org.json.JSONObject;

/** Single-controller LAN remote. No persistent pairing or platform key injection. */
final class Remote {
    interface Listener { void receive(int key, String text); }
    interface Files {
        byte[] backup();
        boolean restore(byte[] data);
        String check(byte[] data);
    }
    private final Files files;
    private final Listener listener;
    private final byte[] page;
    private final SecureRandom rng=new SecureRandom();
    private ServerSocket socket;
    private String address="", pin="", token="";
    private InetAddress controller;
    private long deadline, tokenUntil;
    private int tries;
    private static long now(){return SystemClock.elapsedRealtime();}

    Remote(InputStream in, Listener listener, Files files) throws IOException {
        this.files=files;
        this.listener=listener;
        try(InputStream input=in; ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=input.read(buf))!=-1;)data.write(buf,0,n);
            page=data.toByteArray();
        }
    }
    private void start() throws IOException {
        if(socket!=null)return;
        for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces())){
            if(!(ni.getName().startsWith("wlan")||ni.getName().startsWith("eth")))continue;
            for(InetAddress ip:Collections.list(ni.getInetAddresses())){
                if(!(ip instanceof Inet4Address) || !ip.isSiteLocalAddress())continue;
                ServerSocket s=new ServerSocket();
                s.setReuseAddress(true);
                try {s.bind(new InetSocketAddress(ip,8787),5);}
                catch(IOException e){s.close();continue;}
                socket=s;
                address=ip.getHostAddress()+":8787";
                new Thread(()->serve(s),"SchleimOS LAN").start();
                return;
            }
        }
        throw new IOException("Kein Heimnetz verfügbar");
    }

    synchronized String control(String action){
        try {
            if("stop".equals(action)){token="";pause();}
            if("pair".equals(action)){
                start();
                pin=String.format(Locale.ROOT,"%06d",rng.nextInt(1000000));
                tries=5;
                deadline=now()+120000;
            }
            if("cancel".equals(action)||now()>=deadline||tries<=0)pin="";
            if(now()>=tokenUntil)token="";
            if(token.isEmpty()&&pin.isEmpty())pause();
            return new JSONObject().put("url",socket==null?"":"http://"+address)
              .put("pin",pin).put("paired",!token.isEmpty()).toString();
        }catch(Exception e){return "{\"error\":true}";}
    }
    synchronized void pause(){
        pin="";
        if(socket!=null){try{socket.close();}catch(IOException ignored){}socket=null;}
    }
    synchronized void resume(){
        if(!token.isEmpty()&&now()<tokenUntil)try{start();}catch(IOException ignored){token="";}
    }
    private void serve(ServerSocket s){
        try{s.setSoTimeout(2000);}catch(IOException e){return;}
        while(!s.isClosed()){
            try(Socket c=s.accept()){
                c.setSoTimeout(1800);
                if(c.getInetAddress().isSiteLocalAddress())request(c,s);
            }catch(IOException ignored){}
            synchronized(this){if(s==socket)control("status");}
        }
    }
    private static String line(InputStream in) throws IOException{
        StringBuilder text=new StringBuilder();
        while(text.length()<2048){
            int b=in.read();
            if(b<0)throw new EOFException();
            if(b=='\n')return text.toString().trim();
            if(b!='\r')text.append((char)b);
        }
        throw new IOException();
    }
    private void request(Socket c,ServerSocket s)throws IOException{
        DataInputStream in=new DataInputStream(new BufferedInputStream(c.getInputStream()));
        String[] parts=line(in).split(" ");
        if(parts.length!=3)return;
        Map<String,String> headers=new HashMap<>();
        for(int i=0;;i++){
            String h=line(in);
            if(h.isEmpty())break;
            int k=h.indexOf(':');
            if(i>=48||k<1)return;
            String name=h.substring(0,k).toLowerCase(Locale.ROOT);
            if(headers.put(name,h.substring(k+1).trim())!=null)return;
        }
        if(!address.equals(headers.get("host")))return;
        if("GET".equals(parts[0])&&"/".equals(parts[1])){
            reply(c,"200 OK","text/html",page);return;
        }
        String len=headers.get("content-length");
        if(!"POST".equals(parts[0])||!("http://"+address).equals(headers.get("origin"))||
            len==null||!len.matches("[0-9]{1,7}")||headers.containsKey("transfer-encoding")){
            reply(c,"403 Forbidden");return;
        }
        int size=Integer.parseInt(len);
        String path=parts[1];
        if(path.equals("/backup")||path.equals("/restore")||path.equals("/update")){
            String auth=headers.get("x-schleim-token");
            if(!authorized(s,c,auth)){reply(c,"401 Unauthorized");return;}
            int max=path.equals("/backup")?0:path.equals("/restore")?Vault.MAX_FILE_BYTES:UpdateCheck.MAX_BYTES;
            if(size>max||!"application/octet-stream".equals(headers.get("content-type"))){
                reply(c,"400 Bad Request");return;
            }
            byte[] binary=new byte[size];
            long end=now()+18000;
            for(int offset=0;offset<size;){
                int n=in.read(binary,offset,size-offset);
                if(n<1||now()>end)return;
                offset+=n;
            }
            if(!authorized(s,c,auth)){reply(c,"401 Unauthorized");return;}
            if(path.equals("/backup")){
                byte[] blob=files.backup();
                if(blob==null)reply(c,"409 Conflict","text/plain","Am TV zuerst die Sicherung erstellen.".getBytes("UTF-8"));
                else reply(c,"200 OK","application/octet-stream",blob);
            }else if(path.equals("/restore")){
                if(files.restore(binary))reply(c,"204 No Content");
                else reply(c,"409 Conflict","text/plain","Datei ungültig oder Sicherung noch aktiv.".getBytes("UTF-8"));
            }else{
                reply(c,"200 OK","text/plain",files.check(binary).getBytes("UTF-8"));
            }
            return;
        }
        if(size>999){reply(c,"400 Bad Request");return;}
        byte[] raw=new byte[Integer.parseInt(len)];
        in.readFully(raw);
        String body=new String(raw,"UTF-8");
        synchronized(this){
            if(socket!=s)return;
            if("/pair".equals(parts[1])&&now()<deadline&&tries>0&&!pin.isEmpty()){
                tries--;
                if(pin.equals(body)){
                    byte[] bytes=new byte[32];rng.nextBytes(bytes);
                    token=Base64.encodeToString(bytes,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
                    tokenUntil=now()+12*3600000L;
                    controller=c.getInetAddress();
                    pin="";
                    reply(c,"200 OK","application/json",("{\"token\":\""+token+"\"}").getBytes("UTF-8"));
                    return;
                }
            }
            if(token.isEmpty()||now()>=tokenUntil||!c.getInetAddress().equals(controller)||!body.startsWith(token+":")){
                reply(c,"401 Unauthorized");return;
            }
            String v=body.substring(token.length()+1);
            if("/leave".equals(parts[1]))token="";
            else if("/key".equals(parts[1])&&v.matches("4|19|2[0-3]|82|10[0-4]|126"))
                listener.receive(Integer.parseInt(v),null);
            else if("/text".equals(parts[1])&&v.length()<=64)
                listener.receive(100,v);
            else {reply(c,"400 Bad Request");return;}
        }
        reply(c,"204 No Content");
    }
    private synchronized boolean authorized(ServerSocket s,Socket c,String auth){
        return socket==s&&!token.isEmpty()&&now()<tokenUntil&&token.equals(auth)&&c.getInetAddress().equals(controller);
    }
    private void reply(Socket c,String status)throws IOException{reply(c,status,"text/plain",new byte[0]);}
    private void reply(Socket c,String status,String mime,byte[] data)throws IOException{
        OutputStream out=c.getOutputStream();
        String headers="HTTP/1.1 "+status+"\r\nConnection: close\r\nContent-Type: "+mime+
            (mime.startsWith("text/")?"; charset=utf-8":"")+"\r\nX-Content-Type-Options: nosniff\r\n"+
            "Cache-Control: no-store\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\n"+
            "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:; connect-src 'self'; frame-ancestors 'none'\r\n"+
            "Content-Length: "+data.length+"\r\n\r\n";
        out.write(headers.getBytes("US-ASCII"));out.write(data);out.flush();
    }
}
