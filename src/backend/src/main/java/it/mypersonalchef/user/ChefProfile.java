package it.mypersonalchef.user;

import java.util.ArrayList;
import java.util.List;

/** Embedded in {@link User}: read together with the user, never queried alone. */
public class ChefProfile {

    private String displayName;
    private String city;
    private String bio;
    private List<String> cuisines = new ArrayList<>();
    private ChefProfileStatus status = ChefProfileStatus.INCOMPLETE;

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public List<String> getCuisines() { return cuisines; }
    public void setCuisines(List<String> cuisines) { this.cuisines = cuisines; }
    public ChefProfileStatus getStatus() { return status; }
    public void setStatus(ChefProfileStatus status) { this.status = status; }
}
