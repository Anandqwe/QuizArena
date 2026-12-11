package com.quizarena.quizbattle.config;

/**
 * XML-configured settings bean holding default room capacity and question countdown timer.
 */
public class GameSettingsBean {

    private int defaultRoomSize = 20;
    private int questionTimerSeconds = 20;

    public int getDefaultRoomSize() {
        return defaultRoomSize;
    }

    public void setDefaultRoomSize(int defaultRoomSize) {
        this.defaultRoomSize = defaultRoomSize;
    }

    public int getQuestionTimerSeconds() {
        return questionTimerSeconds;
    }

    public void setQuestionTimerSeconds(int questionTimerSeconds) {
        this.questionTimerSeconds = questionTimerSeconds;
    }
}
