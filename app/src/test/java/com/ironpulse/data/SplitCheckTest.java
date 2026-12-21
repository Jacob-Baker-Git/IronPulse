package com.ironpulse.data;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class SplitCheckTest {
    private static final Set<String> PUSH = Set.of("Push", "Arms"), PULL = Set.of("Pull", "Arms"),
            LEGS = Set.of("Legs"), UPPER = Set.of("Push", "Pull"), FULL = Set.of("Push", "Pull", "Legs");

    @SafeVarargs private static String split(Set<String>... days) { return SplitCheck.detect(Arrays.asList(days)); }

    @Test public void pushThreeTimesAWeekIsNotABroSplit() {
        assertEquals("Custom", split(PUSH, PUSH, PUSH));
        assertEquals(List.of("Each week you train push 3×.",
                "Add pull and leg work to cover every major muscle group."),
                SplitCheck.customAdvice(List.of(PUSH, PUSH, PUSH)));
    }

    @Test public void onceAWeekEachIsABroSplit() {
        assertEquals("Bro Split", split(PUSH, PULL));
    }

    @Test public void knownSplitsAreRecognised() {
        assertEquals("Push/Pull/Legs", split(PUSH, PULL, LEGS));
        assertEquals("Upper/Lower", split(UPPER, LEGS, UPPER, LEGS));
        assertEquals("Full Body", split(FULL, FULL, FULL));
        assertEquals("None", split());
    }

    @Test public void onePushDayIsNotFullBody() {
        assertEquals("Custom", split(PUSH));
    }

    @Test public void noLegsIsNotPushPullLegs() {
        assertEquals("Custom", split(PUSH, PULL, PUSH));
        assertEquals(List.of("Each week you train push 2× and pull 1×.",
                "Add leg work to cover every major muscle group.",
                "Aim for twice a week on pull for more growth."),
                SplitCheck.customAdvice(List.of(PUSH, PULL, PUSH)));
    }
}
