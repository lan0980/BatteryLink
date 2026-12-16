package io.lan.batterylink;

import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

// The owner's usual viewing code travels only inside the QR. A fresh keypair is
// generated on each display. A return invitation carries no viewing code.
final class Pair {
    static final SecureRandom RNG=new SecureRandom();
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    static String b64(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static byte[] hash(String label,byte[] data)throws Exception{
        MessageDigest h=MessageDigest.getInstance("SHA-256");
        h.update(bytes("BL21/"+label+"/"));return h.digest(data);
    }
    static KeyPair keys()throws Exception{
        KeyPairGenerator gen=KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"),RNG);return gen.generateKeyPair();
    }
    static String pub(KeyPair keys){return b64(keys.getPublic().getEncoded());}
    static PublicKey parseKey(String text)throws Exception{
        if(!text.matches("[A-Za-z0-9_-]{122}"))throw new IllegalArgumentException();
        PublicKey k=KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getUrlDecoder().decode(text)));
        if(!text.equals(b64(k.getEncoded())))throw new IllegalArgumentException();
        return k;
    }
    static String offer(String code,KeyPair owner){return "BL21:"+Wire.normalize(code)+":"+pub(owner);}
    static String code(String offer)throws Exception{
        if(offer==null || offer.length()!=150 || !offer.startsWith("BL21:") || offer.charAt(27)!=':')throw new IllegalArgumentException();
        parseKey(offer.substring(28));return Wire.normalize(offer.substring(5,27));
    }
    static String inbox(String offer)throws Exception{return "bpi_"+b64(hash("invite",bytes(offer)));}
    final String reply,delivery,receipt,pin,client;
    private final SecretKeySpec key;
    private Pair(String offer,String client,PrivateKey mine,String other)throws Exception{
        this.client=client;
        KeyAgreement ka=KeyAgreement.getInstance("ECDH");
        ka.init(mine);ka.doPhase(parseKey(other),true);
        byte[] secret=hash(offer+"/"+client,ka.generateSecret());
        key=new SecretKeySpec(hash("session",secret),"AES");
        reply="bpa_"+b64(hash("answer",secret));delivery="bpd_"+b64(hash("code",secret));
        receipt="bpr_"+b64(hash("done",secret));
        byte[] pinBytes=hash("verify",secret);
        int n=((pinBytes[0]&255)<<16)|((pinBytes[1]&255)<<8)|(pinBytes[2]&255);
        pin=String.format(Locale.ROOT,"%06d",n%1000000);
    }
    static Pair scan(String offer)throws Exception{
        code(offer);KeyPair k=keys();return new Pair(offer,pub(k),k.getPrivate(),offer.substring(28));
    }
    String hello()throws Exception{return client+"."+seal("invite","ask");}
    static Pair accept(String offer,KeyPair owner,String msg)throws Exception{
        if(msg.length()>256 || msg.indexOf('.')!=122)throw new IllegalArgumentException();
        String sender=msg.substring(0,122);
        Pair p=new Pair(offer,sender,owner.getPrivate(),sender);
        if(!"ask".equals(p.read("invite",msg.substring(123))))throw new IllegalArgumentException();
        return p;
    }
    String seal(String kind,String content)throws Exception{
        byte[] iv=new byte[12];RNG.nextBytes(iv);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));cipher.updateAAD(bytes(kind));
        return b64(iv)+"."+b64(cipher.doFinal(bytes(content)));
    }
    String read(String kind,String msg)throws Exception{
        if(msg.length()>180 || msg.indexOf('.')!=16)throw new IllegalArgumentException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.getUrlDecoder().decode(msg.substring(0,16))));
        cipher.updateAAD(bytes(kind));
        return new String(cipher.doFinal(Base64.getUrlDecoder().decode(msg.substring(17))),StandardCharsets.US_ASCII);
    }
    static BitMatrix image(String value,int size)throws Exception{
        Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.MARGIN,4);hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);
        return new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,size,size,hints);
    }
    static String decode(byte[] frame,int width,int height)throws Exception{
        int side=Math.min(width,height);
        LuminanceSource src=new PlanarYUVLuminanceSource(frame,width,height,(width-side)/2,(height-side)/2,side,side,false);
        String data=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(src))).getText();
        code(data);return data;
    }
}
