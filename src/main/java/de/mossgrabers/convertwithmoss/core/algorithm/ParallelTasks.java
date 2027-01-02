// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2027
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.core.algorithm;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sound.sampled.UnsupportedAudioFileException;


/**
 * Processes several audio samples at the same time to use all cores of the processor. The tasks
 * must be independent of each other, therefore the result is the same as if they are executed one
 * after the other.
 *
 * @author Jürgen Moßgraber
 */
final class ParallelTasks
{
    /** It is not worth to use several threads if there are fewer bytes to process in total. */
    private static final int             MINIMUM_SIZE    = 200000;
    /**
     * The memory which is required for the conversion of 1 byte of audio data. The audio is
     * converted to double values (8 bytes for each 2 or 3 bytes) and exists several times.
     */
    private static final int             MEMORY_FACTOR   = 16;
    /** The part of the maximum memory which can be used by all tasks together. */
    private static final int             MEMORY_DIVISOR  = 4;
    private static final int             NUMBER_OF_CORES = Runtime.getRuntime ().availableProcessors ();

    // The threads end automatically if they are not used for a minute and do not prevent the
    // application from closing
    private static final ExecutorService EXECUTOR        = Executors.newCachedThreadPool (WorkerThread::new);


    /** A task which processes one of several elements. */
    interface IndexedTask
    {
        /**
         * Execute the task.
         *
         * @param index The index of the element to process
         * @throws IOException Could not read or convert a sample
         * @throws UnsupportedAudioFileException The audio format is not supported
         */
        void execute (int index) throws IOException, UnsupportedAudioFileException;
    }


    /** Used to identify the threads which already execute a task. */
    private static final class WorkerThread extends Thread
    {
        /**
         * Constructor.
         *
         * @param runnable The runnable to execute
         */
        private WorkerThread (final Runnable runnable)
        {
            super (runnable, "Audio processing");
            this.setDaemon (true);
        }
    }


    /**
     * Private due to helper class.
     */
    private ParallelTasks ()
    {
        // Intentionally empty
    }


    /**
     * Execute a task for each element. Returns after all of them are finished. If there is an error
     * no further ones are started and the error of the first element with an error is thrown.
     *
     * @param count The number of elements
     * @param largestSize The number of bytes of the largest audio data to process. Limits the
     *            number of tasks which are executed at the same time, so that the memory is
     *            sufficient
     * @param task The task to execute
     * @throws IOException Could not read or convert a sample
     * @throws UnsupportedAudioFileException The audio format is not supported
     */
    static void execute (final int count, final int largestSize, final IndexedTask task) throws IOException, UnsupportedAudioFileException
    {
        final int numberOfThreads = getNumberOfThreads (count, largestSize);
        if (numberOfThreads <= 1)
        {
            for (int i = 0; i < count; i++)
                task.execute (i);
            return;
        }

        final AtomicInteger nextIndex = new AtomicInteger (0);
        final AtomicBoolean hasError = new AtomicBoolean (false);
        final Exception [] errors = new Exception [count];
        final Callable<Void> worker = () -> {
            // The indices are assigned in ascending order, therefore all elements in front of one
            // with an error are always processed
            int index = 0;
            while (!hasError.get () && (index = nextIndex.getAndIncrement ()) < count)
            {
                boolean isFinished = false;
                try
                {
                    task.execute (index);
                    isFinished = true;
                }
                catch (final IOException | UnsupportedAudioFileException | RuntimeException ex)
                {
                    errors[index] = ex;
                }
                finally
                {
                    // Also stops the other threads if there is not enough memory
                    if (!isFinished)
                        hasError.set (true);
                }
            }
            return null;
        };

        final List<Callable<Void>> workers = new ArrayList<> (numberOfThreads);
        for (int i = 0; i < numberOfThreads; i++)
            workers.add (worker);
        try
        {
            for (final Future<Void> result: EXECUTOR.invokeAll (workers))
                result.get ();
        }
        catch (final ExecutionException ex)
        {
            // All exceptions of the tasks are already handled, e.g. not enough memory
            if (ex.getCause () instanceof final Error error)
                throw error;
            throw new IOException (ex);
        }
        catch (final InterruptedException ex)
        {
            Thread.currentThread ().interrupt ();
            throw new IOException (ex);
        }

        for (final Exception error: errors)
            throwError (error);
    }


    private static int getNumberOfThreads (final int count, final int largestSize)
    {
        // Do not start further threads from a task, all cores are already used
        if (count <= 1 || (long) largestSize * count < MINIMUM_SIZE || Thread.currentThread () instanceof WorkerThread)
            return 1;
        final long availableMemory = Runtime.getRuntime ().maxMemory () / MEMORY_DIVISOR;
        final long memoryPerTask = Math.max (1L, (long) largestSize * MEMORY_FACTOR);
        return (int) Math.min (Math.min (count, NUMBER_OF_CORES), availableMemory / memoryPerTask);
    }


    private static void throwError (final Exception error) throws IOException, UnsupportedAudioFileException
    {
        switch (error)
        {
            case null -> {
                // No error
            }
            case final IOException ex -> throw ex;
            case final UnsupportedAudioFileException ex -> throw ex;
            case final RuntimeException ex -> throw ex;
            default -> throw new IOException (error);
        }
    }
}
