package com.skillswap.skillservice.model;

import jakarta.persistence.*;

@Entity
@Table(name = "skills")
public class Skill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "average_rating", nullable = false)
    private double averageRating = 0.0;

    @Column(name = "rating_count", nullable = false)
    private long ratingCount = 0L;

    @Column(name = "rating_sum", nullable = false)
    private long ratingSum = 0L;

    public Skill() {
    }

    public Skill(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public double getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(double averageRating) {
        this.averageRating = averageRating;
    }

    public long getRatingCount() {
        return ratingCount;
    }

    public void setRatingCount(long ratingCount) {
        this.ratingCount = ratingCount;
    }

    public long getRatingSum() {
        return ratingSum;
    }

    public void setRatingSum(long ratingSum) {
        this.ratingSum = ratingSum;
    }

    public void applyReviewAdded(int rating) {
        this.ratingCount += 1;
        this.ratingSum += rating;
        recalculateAverageRating();
    }

    public void applyReviewDeleted(int rating) {
        if (this.ratingCount <= 1) {
            this.ratingCount = 0;
            this.ratingSum = 0;
            this.averageRating = 0.0;
            return;
        }
        this.ratingCount -= 1;
        this.ratingSum = Math.max(0L, this.ratingSum - rating);
        recalculateAverageRating();
    }

    public void mergeRatingsFrom(Skill other) {
        if (other == null || other.ratingCount <= 0) {
            return;
        }
        this.ratingCount += other.ratingCount;
        this.ratingSum += other.ratingSum;
        recalculateAverageRating();
    }

    private void recalculateAverageRating() {
        if (this.ratingCount <= 0) {
            this.averageRating = 0.0;
        } else {
            this.averageRating = Math.round((this.ratingSum * 100.0) / this.ratingCount) / 100.0;
        }
    }
}
