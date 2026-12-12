import java.io.File;
import org.openpmca.filmlab.Shots;

/** Writes the screens to the directory given, and the launcher icon to the file given. */
public class Render {
    public static void main(String[] args) throws Exception {
        Shots.all(new File(args[0]), new File(args[1]));
    }
}
