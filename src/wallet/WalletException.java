package wallet;

/** Error that maps directly to an HTTP status code. */
public class WalletException extends RuntimeException {
    public final int status;
    public WalletException(int status, String message) {
        super(message);
        this.status = status;
    }
}
