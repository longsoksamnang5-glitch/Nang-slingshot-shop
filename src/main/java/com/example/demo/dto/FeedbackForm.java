package com.example.demo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public class FeedbackForm {

    @Min(value = 1, message = "Choose at least 1 star")
    @Max(value = 5, message = "Choose no more than 5 stars")
    private Integer stars;

    @Size(max = 500, message = "Comment must be 500 characters or fewer")
    private String comment;

    public Integer getStars() { return stars; }
    public void setStars(Integer stars) { this.stars = stars; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}
