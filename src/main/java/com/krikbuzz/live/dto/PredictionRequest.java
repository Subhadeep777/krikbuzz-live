
package com.krikbuzz.live.dto;

import com.krikbuzz.live.entity.PredictionBucket;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;

public class PredictionRequest {

    @NotNull(message = "Innings number is required")
    @Min(value = 1, message = "Invalid innings number")
    private Integer innings;

    @NotNull(message = "Over number is required")
    @Min(value = 1, message = "Invalid over number")
    private Integer over;

    @NotNull(message = "Prediction bucket is required")
    private PredictionBucket bucket;

    public PredictionRequest() {
    }

    public Integer getInnings() {
        return innings;
    }

    public void setInnings(Integer innings) {
        this.innings = innings;
    }

    public Integer getOver() {
        return over;
    }

    public void setOver(Integer over) {
        this.over = over;
    }

    public PredictionBucket getBucket() {
        return bucket;
    }

    public void setBucket(PredictionBucket bucket) {
        this.bucket = bucket;
    }
}
