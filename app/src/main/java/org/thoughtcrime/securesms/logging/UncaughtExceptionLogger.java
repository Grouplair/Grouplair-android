package org.thoughtcrime.securesms.logging;

import org.session.libsignal.utilities.Log;

import androidx.annotation.NonNull;

public class UncaughtExceptionLogger implements Thread.UncaughtExceptionHandler {

  private static final String TAG = UncaughtExceptionLogger.class.getSimpleName();

  private final Thread.UncaughtExceptionHandler originalHandler;

  private final android.content.Context context;

  public UncaughtExceptionLogger(@NonNull android.content.Context context, @NonNull Thread.UncaughtExceptionHandler originalHandler) {
    this.context = context;
    this.originalHandler = originalHandler;
  }

  @Override
  public void uncaughtException(Thread t, Throwable e) {
    org.thoughtcrime.securesms.grouplair.CrashMarker.set(context);
    Log.e(TAG, "", e);
    Log.blockUntilAllWritesFinished();
    originalHandler.uncaughtException(t, e);
  }
}
