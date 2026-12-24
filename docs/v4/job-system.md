# v4 Job System

The code is in `src/Ross/Modules`: `Job`, `JobScheduler`, `JobGroup`, `LoadRecipe`, `CancelToken`.
`JobModule` owns the scheduler as `jobModule.scheduler`.

## Lanes

A ready job goes to one of three lanes:

| Lane | Jobs | Run by |
|---|---|---|
| Frame | neither `background` nor `glThread` | the 3 workers; taken before streaming jobs |
| Streaming | `background = true` | the workers, at most 2 at once |
| GL | `glThread = true` | the render thread, in `drainGl`, up to 2 ms per frame |

At least one worker is therefore always free for frame work. Within a lane the order is `priority`
(`CRITICAL` first, `IDLE` last), then longest previous duration, then first ready. `IDLE` jobs are not skipped
when a frame runs over budget.

`drainGl` checks the budget after each job, so one long upload can overrun it.

- `submit(job)` starts a run.
- `runAndWait(jobs)` submits the list and waits for its frame jobs. The update tick uses it, and the calling
  thread runs queued frame jobs while it waits.
- `runAndWaitOnGlThread(jobs)` also waits for the GL jobs in the list and runs them on the caller. Startup uses it.
- `shutdown()` cancels everything queued. Running jobs finish.

Jobs returned by a layer's or scene's `render()` do not use these lanes. All of them run on the render thread in
the frame that returned them, with no budget.

## Job states

`NEW -> WAITING -> QUEUED -> RUNNING`, ending in `DONE`, `FAILED` or `CANCELLED`.

- An exception from `code()` or `postCode()` is logged and the job ends `FAILED`.
- Cancel through a `CancelToken` or the job's group. A job cancelled before it starts never runs `code()`.
  A running job should poll `isCancelled()` and return early. Both end `CANCELLED`.
- `postCode()` runs after `code()` and all subtasks, only if nothing failed or was cancelled.
- `await()` blocks until the run ends. Never call it from a job.

## Dependencies

Fill `dependsOn` before `submit`; it is read then. The job is released once, when every listed job has finished,
and runs only if all of them are `DONE`. If any ends `FAILED` or `CANCELLED`, the dependent ends `CANCELLED`
without running, and so on down the chain.

A dependency that was never submitted holds its dependent back for ever.

## Subtasks

`addSubtask(child)` forks a job from inside `code()`. The parent does not finish until all children have.
A child takes the parent's priority and `background` flag, and its token and group if it has none.
A failed child makes the parent `FAILED`; a cancelled child makes it `CANCELLED`.

## Reused jobs

A finished job can be submitted again, which starts a fresh run. `submit` returns false and does nothing if a run
is still in progress. Submit a reused dependency before its dependent, or the result of its previous run counts.
A job cannot resubmit itself from `code()` or `postCode()`, because its run has not ended.

## JobGroup

A group holds everything one owner started. Set `job.group` before submitting.

- `cancel()` is permanent. Jobs submitted afterwards are cancelled too.
- `inFlight()` counts submitted, unfinished runs.
- `awaitIdle()` blocks until that count is 0. Cancelled jobs stay in flight until the scheduler reaches them.

## LoadRecipe

One worker step in the streaming lane, then an optional upload step on the GL lane that receives its result.

```java
LoadRecipe.Handle<RockData> rocks = LoadRecipe
        .cpu("rocks[3,7]", cancelled -> placeRocks(tile, cancelled))   // worker
        .needs(terrainJob)                                             // submitted earlier
        .group(sceneJobs)
        .thenUpload(data -> instances.put(chunk, data))                // GL thread
        .submit(scheduler);

rocks.cancel();   // if the chunk leaves range
```

If the load throws, or a needed job does not end `DONE`, the upload is skipped.
`Handle.cancel()` cancels that recipe only. `Handle.lastJob()` is what another recipe passes to `needs`.
A recipe is submitted once.

## Two traps

**Do not call `awaitIdle()` on the GL thread.** Queued GL jobs can only finish there, so it can hang.
Drain the lane instead:

```java
group.cancel();
while (group.inFlight() > 0) {
    scheduler.drainGl(config.glUploadBudgetMs());   // EngineConfig
}
```

**A frame job must not depend on a streaming or GL job.** `runAndWait` would wait for the other lane, and
it would hang if the GL thread is the one waiting. The same applies to a `glThread` subtask of a frame job.

## Tests

Plain Java tests are in [`test/Ross/Modules`](../../test/Ross/Modules): `JobTest`, `JobSchedulerTest`,
`JobGroupTest` and `LoadRecipeTest`. Each has a `main()`.
