package gale.engine.lib.events;

/**
 * Stand-in for DietrichEvents2's event base, which Augustus's events extend (de.florianmichael.dietrichevents2). An
 * event delivers itself to one listener in {@link #call(Object)}; the bus loops over the listeners of its id.
 */
public abstract class AbstractEvent {
   public abstract void call(Object listener);
}
