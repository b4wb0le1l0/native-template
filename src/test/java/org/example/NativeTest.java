package org.example;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NativeTest {
    private final String library = System.getProperty("example.library");

    interface Missing {
        int no_such_function();
    }

    interface BadParameter {
        int calculate(boolean flag);
    }

    interface BadResult {
        String read_value();
    }

    interface ExtraMath {
        @NativeName("hypot")
        double distance(double x, double y);
    }

    @Test
    void mixedArgumentsAndNumbers() {
        var example = Native.load(library, Main.Example.class);
        assertEquals(16.0, example.calculate(2, 3.5, 4.0f));
        assertEquals(5_000_000_000L, example.identity64(5_000_000_000L));
        assertEquals(-1.25f, example.half(-2.5f));
    }

    @Test
    void callsTwoLibrariesInTurn() {
        var example = Native.load(library, Main.Example.class);
        var math = Native.load(Main.mathLibrary(), Main.MathLibrary.class);
        example.store(42);
        assertEquals(4.0, math.sqrt(16));
        assertEquals(42, example.read());
        example.store(-7);
        assertEquals(1024.0, math.pow(2, 10));
        assertEquals(-7, example.read());
        assertEquals(9.0, math.sqrt(81));
    }

    @Test
    void bindsNewInterfaceByAnnotation() {
        var math = Native.load(Main.mathLibrary(), ExtraMath.class);
        assertEquals(5.0, math.distance(3, 4));
    }

    @Test
    void passesAsciiStrings() {
        var example = Native.load(library, Main.Example.class);
        assertEquals(5L, example.length("Hello"));
        assertEquals(0L, example.length(""));
        assertThrows(IllegalArgumentException.class, () -> example.length("a\0b"));
        assertThrows(IllegalArgumentException.class, () -> example.length("Привет"));
        assertThrows(IllegalArgumentException.class, () -> example.length(null));
    }

    @Test
    void missingLibraryOrSymbol() {
        assertThrows(IllegalArgumentException.class, () -> Native.load(library + ".missing", Main.Example.class));
        var error = assertThrows(IllegalArgumentException.class, () -> Native.load(library, Missing.class));
        assertTrue(error.getMessage().contains("no_such_function"));
    }

    @Test
    void rejectsUnsupportedSignatures() {
        assertThrows(IllegalArgumentException.class, () -> Native.load(library, BadParameter.class));
        assertThrows(IllegalArgumentException.class, () -> Native.load(library, BadResult.class));
        assertThrows(IllegalArgumentException.class, () -> Native.load(library, String.class));
    }
}
