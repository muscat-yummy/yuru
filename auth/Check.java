import yuru.internal.auth.MinecraftAuth;
import yuru.internal.auth.java.JavaAuthManager;
import yuru.internal.auth.msa.model.MsaDeviceCode;
import yuru.internal.gson.Gson;

public class Check {
  public static void main(String[] args) {
    var builder = JavaAuthManager.create(MinecraftAuth.createHttpClient());
    if(yuru.internal.auth.bedrock.BedrockAuthManager.create(MinecraftAuth.createHttpClient(),"1.26.50")==null)throw new AssertionError();
    if (builder == null || !new Gson().toJson(true).equals("true")) throw new AssertionError();
    var code = new MsaDeviceCode(12345L, 5000L, "test", "ABC123", "https://www.microsoft.com/link");
    if (!code.getDirectVerificationUri().contains("ABC123")) throw new AssertionError();
    System.out.println("MinecraftAuth Java builder, device link and isolated Gson OK");
  }
}
