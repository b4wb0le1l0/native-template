package org.example;

public class Main {
    interface Example {
        double calculate(int a, double b, float c);
        long identity64(long value);
        float half(float value);

        @NativeName("store_value")
        void store(int value);

        @NativeName("read_value")
        int read();

        @NativeName("ascii_length")
        long length(String text);
    }

    interface MathLibrary {
        double sqrt(double x);
        double pow(double x, double y);
    }

    static String mathLibrary() {
        if (System.getProperty("os.name").startsWith("Mac")) {
            return "/usr/lib/libSystem.B.dylib";
        }
        return "libm.so.6";
    }

    public static void main(String[] args) {
        Example example = Native.load(System.getProperty("example.library"), Example.class);
        MathLibrary math = Native.load(mathLibrary(), MathLibrary.class);

        System.out.println("calculate(2, 3.5, 4.0f) = " + example.calculate(2, 3.5, 4.0f));
        System.out.println("identity64(5000000000) = " + example.identity64(5_000_000_000L));
        System.out.println("half(-2.5f) = " + example.half(-2.5f));
        example.store(42);
        System.out.println("Stored value: " + example.read());
        System.out.println("Length of Hello: " + example.length("Hello"));
        System.out.println("Length of empty string: " + example.length(""));
        System.out.println("sqrt(16) = " + math.sqrt(16));
        System.out.println("pow(2, 10) = " + math.pow(2, 10));
    }
}
