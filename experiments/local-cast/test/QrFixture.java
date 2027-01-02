import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
public class QrFixture {
    public static void main(String[] a) throws Exception{
        String value="lgtcast://pair?v=1&host=192.168.255.254&port=65535&pin="+"12".repeat(32)+"&token="+"34".repeat(32);
        String phone="https://studio-preview-production-67765e7d.up.railway.app/cast-test#v=1&h=192.168.255.254&p=65535&s="+"12".repeat(16)+"&k="+"34".repeat(32);
        for(String qr:new String[]{value,phone})for(int n:new int[]{512,256,160}){
            BitMatrix m=new QRCodeWriter().encode(qr,BarcodeFormat.QR_CODE,n,n);
            int[] p=new int[n*n];for(int y=0;y<n;y++)for(int x=0;x<n;x++)p[y*n+x]=m.get(x,y)?0xff000000:0xffffffff;
            String text=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(n,n,p)))).getText();
            if(!text.equals(qr))throw new AssertionError(n);
            System.out.println("PASS QR "+qr.length()+" chars at "+n+"px");
        }
    }
}
