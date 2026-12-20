package com.isg.taskflow;

import android.app.Application;

import com.isg.taskflow.core.di.AppContainer;

/**
 * Point d'entrée global de TaskFlow : initialise AppContainer avant toute Activity.
 */
public class TaskFlowApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppContainer.init(this);
    }
}