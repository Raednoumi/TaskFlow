package com.isg.taskflow.core.contract;

import com.isg.taskflow.core.model.FocusSession;
import java.util.List;

public interface FocusRepository {
    void saveSession(FocusSession session, Callback<FocusSession> cb);
    void getSessions(long fromInclusive, long toExclusive, Callback<List<FocusSession>> cb);
}