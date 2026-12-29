package dev.tuplle.petri4j;

import dev.tuplle.petri4j.arc.Arc;
import dev.tuplle.petri4j.arc.input.InputArc;
import dev.tuplle.petri4j.arc.input.RegularInputArc;
import dev.tuplle.petri4j.arc.output.OutputArc;
import dev.tuplle.petri4j.arc.output.RegularOutputArc;
import dev.tuplle.petri4j.place.Place;
import dev.tuplle.petri4j.transition.Transition;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Setter;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
public class Net {

    @Setter(AccessLevel.NONE)
    private String id;
    private String name;

    private Map<String, Place> places;
    private Map<String, Transition> transitions;
    private Map<String, Arc> arcs;

    @Setter(AccessLevel.NONE)
    private boolean executable;

    public Net() {
        places = new HashMap<>();
        transitions = new HashMap<>();
        arcs = new HashMap<>();
        id = UUID.randomUUID().toString();
        executable = false;
    }

    public Net(String id, String name) {
        this(name);
        this.id = id;
    }

    public Net(String name) {
        this();
        this.name = name;
    }

    /**
     * Builds a regular net from a signed incidence matrix and one token count per place.
     * Rows are places, columns are transitions. A negative entry consumes tokens and
     * a positive entry produces them. A zero entry adds no arc, so a single matrix
     * cannot encode a self-loop.
     *
     * @throws IllegalArgumentException for an empty or ragged matrix, mismatched
     *         marking length or a negative token count
     */
    public static Net fromIncidenceMatrix(int[][] incidence, long[] initialMarking) {
        if (incidence == null || incidence.length == 0 || incidence[0] == null || incidence[0].length == 0)
            throw new IllegalArgumentException("The matrix must have at least one place and one transition");
        if (initialMarking == null || initialMarking.length != incidence.length)
            throw new IllegalArgumentException("Provide one initial token count per place");

        Net net = new Net();
        // Keep getMarking() in the caller's row order even for double-digit place IDs.
        net.places = new LinkedHashMap<>();
        net.transitions = new LinkedHashMap<>();
        int columns = incidence[0].length;
        Transition[] targets = new Transition[columns];
        for (int j = 0; j < columns; j++) {
            String id = "t" + (j + 1);
            targets[j] = new Transition(id, id);
            net.addTransition(targets[j]);
        }
        for (int i = 0; i < incidence.length; i++) {
            if (incidence[i] == null || incidence[i].length != columns)
                throw new IllegalArgumentException("Every row must have " + columns + " columns");
            if (initialMarking[i] < 0)
                throw new IllegalArgumentException("Token counts must be nonnegative");

            String id = "p" + (i + 1);
            Place place = new Place(id, id, initialMarking[i]);
            net.addPlace(place);
            for (int j = 0; j < columns; j++) {
                long change = incidence[i][j];
                if (change == 0) continue;
                Transition transition = targets[j];
                String arcId = id + "-" + transition.getId();
                if (change < 0)
                    net.addArc(new RegularInputArc(arcId, place, transition, -change));
                else
                    net.addArc(new RegularOutputArc(arcId, transition, place, change));
            }
        }
        return net;
    }

    public void addArc(Arc arc) {
        // Rebuild the connections on the next state check, including replaced arcs.
        if (executable) makeSerializable();
        arcs.put(arc.getId(), arc);
    }

    public void addTransition(Transition transition) {
        transitions.put(transition.getId(), transition);
    }

    public void addPlace(Place place) {
        places.put(place.getId(), place);
    }

    public long[] getMarking() {
        return places.values().stream().mapToLong(Place::getResources).toArray();
    }

    public List<Transition> getEnabledTransitions() {
        return transitions.values().stream().filter(Transition::isEnable).collect(Collectors.toList());
    }

    public long[] fireTransition(String id) {
        if (!transitions.containsKey(id))
            throw new IllegalArgumentException("Cannot find transition with id " + id);
        return fireTransition(transitions.get(id));
    }

    public long[] fireTransition(Transition transition) {
        assert transitions.containsKey(transition.getId());
        testState();
        transition.consume();
        testState();
        transition.produce();
        return testState();
    }

    public long[] testState() {
        if (!executable) {
            makeExecutable();
        } else {
            transitions.forEach((id, transition) -> transition.test());
        }
        return getMarking();
    }

    public void makeExecutable() {
        if (executable) return;
        arcs.forEach((id, arc) -> {
            if (arc instanceof InputArc) {
                ((Place) arc.getSource()).addOutputArc((InputArc) arc);
                ((Transition) arc.getTarget()).addInputArc((InputArc) arc);
            } else if (arc instanceof OutputArc) {
                ((Transition) arc.getSource()).addOutputArc((OutputArc) arc);
                ((Place) arc.getTarget()).addInputArc((OutputArc) arc);
            }
        });
        transitions.forEach((id, t) -> t.test());
        executable = true;
    }

    public void makeSerializable() {
        transitions.forEach((k, t) -> t.makeSerializable());
        places.forEach((k, p) -> p.makeSerializable());
        executable = false;
    }
}
