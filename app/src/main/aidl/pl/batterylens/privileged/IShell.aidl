package pl.batterylens.privileged;
import android.os.ParcelFileDescriptor;
interface IShell {
    void destroy() = 16777114;
    int execute(in String[] argv, in ParcelFileDescriptor output) = 1;
}
