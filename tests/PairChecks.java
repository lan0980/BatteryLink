package io.lan.batterylink;
import java.security.KeyPair;
import com.google.zxing.common.BitMatrix;

public class PairChecks {
    interface Attempt {void run()throws Exception;}
    static void reject(Attempt a)throws Exception{
        try{a.run();throw new AssertionError("unexpected acceptance");}catch(Exception expected){}
    }
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String a=Wire.generate(),b=Wire.generate();
        KeyPair owner=Pair.keys();
        String qr=Pair.offer(a,owner);
        check(Pair.code(qr).equals(a));
        for(int size:new int[]{240,400,720}){
            BitMatrix grid=Pair.image(qr,size);
            for(int turn=0;turn<4;turn++){
                byte[] camera=new byte[size*size];
                for(int y=0;y<size;y++)for(int x=0;x<size;x++)camera[y*size+x]=(byte)(grid.get(x,y)?29:215);
                check(Pair.decode(camera,size,size).equals(qr));
                byte[] preview=new byte[1280*720];
                java.util.Arrays.fill(preview,(byte)215);
                for(int y=0;y<size;y++)System.arraycopy(camera,y*size,preview,((720-size)/2+y)*1280+(1280-size)/2,size);
                check(Pair.decode(preview,1280,720).equals(qr));grid.rotate90();
            }
        }
        reject(()->Pair.code("https://example.org"));reject(()->Pair.code(qr.substring(0,132)));
        Pair client=Pair.scan(qr);
        String ask=client.hello();
        check(!ask.contains(b) && !ask.contains(a));
        Pair server=Pair.accept(qr,owner,ask);
        check(client.pin.equals(server.pin) && client.reply.equals(server.reply));
        String ok=server.seal("answer","yes");
        check("yes".equals(client.read("answer",ok)));
        check("no".equals(client.read("answer",server.seal("answer","no"))));
        String transfer=client.seal("deliver",b);
        check(server.read("deliver",transfer).equals(b));
        check("done".equals(client.read("receipt",server.seal("receipt","done"))));
        reject(()->client.read("deliver",ok));
        reject(()->Pair.scan(qr).read("answer",ok));
        reject(()->Pair.accept(qr,Pair.keys(),ask));
        reject(()->server.read("deliver",transfer.substring(0,22)+"!"+transfer.substring(23)));
        System.out.println("PASS QR rotations and sizes, invitation isolation, accept, denial, receipt, invalid QR, wrong key and tamper checks");
    }
}
