package com.isg.taskflow.core.contract;

public interface MediaService {
    void takePhoto(Callback<String> cb);
    void startRecording(Callback<Void> cb);
    void stopRecording(Callback<String> cb);
    void playAudio(String uri, Callback<Void> cb);
    void stopPlayback();
    void release();
}