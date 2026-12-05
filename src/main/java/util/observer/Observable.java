package util.observer;

/**
 * Observable interface implemented by services that notify UI controllers on state changes.
 *
 * @param <E> the type of event data
 */
public interface Observable<E> {
    void addObserver(Observer<E> observer);
    void removeObserver(Observer<E> observer);
    void notifyObservers(E event);
}