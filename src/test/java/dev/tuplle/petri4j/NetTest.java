package dev.tuplle.petri4j;

import dev.tuplle.petri4j.arc.input.InhibitorArc;
import dev.tuplle.petri4j.arc.input.ReadArc;
import dev.tuplle.petri4j.arc.input.RegularInputArc;
import dev.tuplle.petri4j.arc.input.ResetArc;
import dev.tuplle.petri4j.arc.output.RegularOutputArc;
import dev.tuplle.petri4j.place.Place;
import dev.tuplle.petri4j.transition.Transition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class NetTest {

    private static final String NET_ID = "n1";
    private static final String TRANSITION_ID = "t1";
    private static final String PLACE_ID = "p1";
    private static final String ARC_ID = "a1";
    private Net testNet;

    @BeforeAll
    static void setup() {
//        System.out.println("@BeforeAll - executes once before all test methods in this class");
    }

    @BeforeEach
    void init() {
//        System.out.println("@BeforeEach - executes before each test method in this class");
        testNet = new Net(NET_ID, "Test");
        testNet.addPlace(new Place(PLACE_ID, "P1", 1));
        testNet.addTransition(new Transition(TRANSITION_ID, "T1"));
        testNet.addArc(new RegularInputArc(ARC_ID, testNet.getPlaces().get(PLACE_ID), testNet.getTransitions().get(TRANSITION_ID), 1L));
        //System.out.println("Created petri net [" + testNet.getId() + "] " + testNet.getName());
    }

    @Test
    void shouldFireWeightedTransitionsInMatrixOrder() {
        Net net = Net.fromIncidenceMatrix(new int[][]{{-2, 1}, {3, -3}, {0, 0}}, new long[]{2, 0, 5});
        assertEquals(4, net.getArcs().size());
        assertArrayEquals(new long[]{0, 3, 5}, net.fireTransition("t1"));
        assertThrows(IllegalStateException.class, () -> net.fireTransition("t1"));
        assertArrayEquals(new long[]{1, 0, 5}, net.fireTransition("t2"));
    }

    @Test
    void shouldCheckInputWeightsOnTheFirstStateQuery() {
        Net net = Net.fromIncidenceMatrix(new int[][]{{-1}}, new long[]{0});

        assertArrayEquals(new long[]{0}, net.testState());
        assertTrue(net.getEnabledTransitions().isEmpty());
        assertThrows(IllegalStateException.class, () -> net.fireTransition("t1"));
    }

    @Test
    void shouldEnableSourceTransitionsOnTheFirstStateQuery() {
        Net net = Net.fromIncidenceMatrix(new int[][]{{1}}, new long[]{0});

        assertArrayEquals(new long[]{0}, net.testState());
        assertEquals(1, net.getEnabledTransitions().size());
        assertArrayEquals(new long[]{1}, net.fireTransition("t1"));
    }

    @Test
    void shouldReconnectMatrixArcsAfterPreparingForSerialization() {
        Net net = Net.fromIncidenceMatrix(new int[][]{{-1}, {1}}, new long[]{1, 0});
        net.testState();
        net.makeSerializable();

        assertArrayEquals(new long[]{0, 1}, net.fireTransition("t1"));
        assertTrue(net.getEnabledTransitions().isEmpty());
    }

    @Test
    void shouldRespectAnInputArcAddedAfterAStateQuery() {
        Net net = Net.fromIncidenceMatrix(new int[][]{{0}, {1}}, new long[]{0, 0});
        net.testState();
        assertEquals(1, net.getEnabledTransitions().size());

        Place input = net.getPlaces().get("p1");
        net.addArc(new RegularInputArc("in", input, net.getTransitions().get("t1"), 1L));
        net.testState();
        assertTrue(net.getEnabledTransitions().isEmpty());
        assertThrows(IllegalStateException.class, () -> net.fireTransition("t1"));

        input.increase(1L);
        assertArrayEquals(new long[]{0, 1}, net.fireTransition("t1"));
    }

    @Test
    void shouldEnableTransitionsWithoutInputsAndKeepRowOrder() {
        int[][] matrix = new int[12][1];
        matrix[10][0] = 2;
        long[] marking = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
        Net net = Net.fromIncidenceMatrix(matrix, marking);
        assertArrayEquals(marking, net.getMarking());
        net.fireTransition("t1");
        assertArrayEquals(new long[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 14, 11}, net.fireTransition("t1"));
    }

    @Test
    void shouldWidenInputWeightsBeforeNegating() {
        Net net = Net.fromIncidenceMatrix(new int[][]{{Integer.MIN_VALUE}}, new long[]{2147483648L});
        assertArrayEquals(new long[]{0}, net.fireTransition("t1"));
    }

    @Test
    void shouldRejectInvalidMatricesAndMarkings() {
        assertThrows(IllegalArgumentException.class, () -> Net.fromIncidenceMatrix(new int[0][], new long[0]));
        assertThrows(IllegalArgumentException.class, () -> Net.fromIncidenceMatrix(new int[][]{{}}, new long[]{0}));
        assertThrows(IllegalArgumentException.class, () -> Net.fromIncidenceMatrix(new int[][]{{1}, {1, 2}}, new long[2]));
        assertThrows(IllegalArgumentException.class, () -> Net.fromIncidenceMatrix(new int[][]{{1}, null}, new long[2]));
        assertThrows(IllegalArgumentException.class, () -> Net.fromIncidenceMatrix(new int[][]{{1}}, new long[2]));
        assertThrows(IllegalArgumentException.class, () -> Net.fromIncidenceMatrix(new int[][]{{1}}, new long[]{-1}));
    }

    @Test
    void shouldCreateNet() {
        assertNotNull(testNet);
        assertEquals(NET_ID, testNet.getId());
        assertEquals("Test", testNet.getName());
        assertEquals(1, testNet.getPlaces().size());
        assertEquals(1, testNet.getTransitions().size());
        assertEquals(1, testNet.getArcs().size());
        assertEquals(testNet.getArcs().get(ARC_ID).getSource(), testNet.getPlaces().get(PLACE_ID));
        assertEquals(testNet.getArcs().get(ARC_ID).getTarget(), testNet.getTransitions().get(TRANSITION_ID));
    }

    @Test
    void shouldFireTransition() {
        assertNotNull(testNet);
        assertFalse(testNet.isExecutable());
        testNet.makeExecutable();
        assertTrue(testNet.isExecutable());
        assertArrayEquals(new long[]{1L}, testNet.getMarking());
        testNet.fireTransition(TRANSITION_ID);
        assertArrayEquals(new long[]{0L}, testNet.getMarking());
        assertThrows(IllegalStateException.class, () -> testNet.fireTransition(TRANSITION_ID));
    }

    @Test
    void shouldFireWithInhibitorArc() {
        testNet.addPlace(new Place("p2", "P2", 0));
        testNet.addTransition(new Transition("t2", "T2"));
        testNet.addArc(new RegularOutputArc("a2", testNet.getTransitions().get(TRANSITION_ID), testNet.getPlaces().get("p2"), 2L));
        testNet.addArc(new InhibitorArc("a3", testNet.getPlaces().get("p2"), testNet.getTransitions().get("t2"), 1L));

        assertArrayEquals(new long[]{1L,0L}, testNet.getMarking());
        testNet.fireTransition("t2");
        testNet.fireTransition(TRANSITION_ID);
        assertArrayEquals(new long[]{0L,2L}, testNet.getMarking());
        assertThrows(IllegalStateException.class,()-> testNet.fireTransition("t2"));
    }

    @Test
    void shouldFireWithReadArc() {
        testNet.addPlace(new Place("p2", "P2", 0));
        testNet.addTransition(new Transition("t2", "T2"));
        testNet.addArc(new RegularOutputArc("a2", testNet.getTransitions().get(TRANSITION_ID), testNet.getPlaces().get("p2"), 2L));
        testNet.addArc(new ReadArc("a3", testNet.getPlaces().get("p2"), testNet.getTransitions().get("t2"), 2L));

        assertArrayEquals(new long[]{1L,0L}, testNet.getMarking());
        assertThrows(IllegalStateException.class,()-> testNet.fireTransition("t2"));
        testNet.fireTransition(TRANSITION_ID);
        assertArrayEquals(new long[]{0L,2L}, testNet.getMarking());
        testNet.fireTransition("t2");
        assertArrayEquals(new long[]{0L,2L}, testNet.getMarking());
    }

    @Test
    void shouldFireWithResetArc() {
        testNet.addPlace(new Place("p2", "P2", 0));
        testNet.addTransition(new Transition("t2", "T2"));
        testNet.addArc(new RegularOutputArc("a2", testNet.getTransitions().get(TRANSITION_ID), testNet.getPlaces().get("p2"), 2L));
        testNet.addArc(new ResetArc("a3", testNet.getPlaces().get("p2"), testNet.getTransitions().get("t2")));

        assertArrayEquals(new long[]{1L,0L}, testNet.getMarking());
        testNet.fireTransition("t2");
        testNet.fireTransition(TRANSITION_ID);
        assertArrayEquals(new long[]{0L,2L}, testNet.getMarking());
        testNet.fireTransition("t2");
        assertArrayEquals(new long[]{0L,0L}, testNet.getMarking());
    }

}
