package Ross.Modules;

/**
 * Decides where a ready job runs. Implemented by whatever owns the queues, so
 * {@link Job} can release dependents and fork subtasks without knowing them.
 */
interface JobDispatcher {

    /**
     * The job is ready to run: put it where it runs. Called on whichever thread
     * made it ready, never while a job lock is held.
     */
    void dispatch(Job job);
}
