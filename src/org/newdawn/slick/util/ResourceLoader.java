package org.newdawn.slick.util;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

public final class ResourceLoader {

    private ResourceLoader() {
    }

    public static InputStream getResourceAsStream(String ref) throws IOException {
        return new FileInputStream(ref);
    }
}

