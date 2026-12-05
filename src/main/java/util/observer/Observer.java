package util.observer;

/**
 * Observer interface for receiving change notifications.
 *
 * @param <E> the type of event data
 */
public interface Observer<E> {
    void update(E event);
}