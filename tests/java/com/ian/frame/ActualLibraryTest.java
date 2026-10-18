package com.ian.frame;
import java.util.*;
import java.nio.file.*;
import org.json.*;
/** Optional integration fixture: actual library metadata, without image or credential data. */
public final class ActualLibraryTest {
    static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        JSONObject fixture = new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8"));
        JSONArray recipes = fixture.getJSONArray("recipes"), cards = fixture.getJSONArray("cards");
        check(cards.length() == 7, "all seven actual deck cards retained");
        check(recipes.length() == 50, "actual library must contain fifty recipes");
        ArrayList<String> ids = new ArrayList<>(), titles = new ArrayList<>(), categories = new ArrayList<>();
        for (int i=0; i<recipes.length(); i++) {
            JSONObject r=recipes.getJSONObject(i); ids.add(r.getString("id")); titles.add(r.getString("title")); categories.add(r.getString("category"));
        }
        LibraryNavigation n=new LibraryNavigation();
        n.update(ids,categories,titles); check(n.count()==50, "all actual recipes accessible");
        for (int i=0; i<ids.size(); i++) {
            n.filter("All"); n.search(titles.get(i).toUpperCase(Locale.ROOT)); n.update(ids,categories,titles);
            Set<String> results=new HashSet<>();
            for (int page=0; page<n.pages(); page++) { n.page=page; results.addAll(n.pageIds()); }
            check(results.contains(ids.get(i)), "full-title search lost actual recipe " + ids.get(i));
            n.filter(categories.get(i)); n.update(ids,categories,titles);
            check(n.count()>0, "category plus actual title must match");
        }
        Set<String> unique = new TreeSet<>(categories);
        for (String category:unique) {
            n.filter(category); n.search(""); n.update(ids,categories,titles);
            check(n.count()==Collections.frequency(categories,category), "actual category count");
        }
        n.search("unmatchablezzxqv"); n.update(ids,categories,titles); n.swipe(1); check(n.count()==0, "empty search safe");
        Set<String> photos=new TreeSet<>(); int preview=0;
        for(int i=0;i<cards.length();i++) {
            JSONObject card=cards.getJSONObject(i); String id=card.getString("id");
            if(LibraryNavigation.photo(id,card.getString("type")))photos.add(id);
            if(LibraryNavigation.recipeCard(id))preview++;
        }
        check(photos.equals(new TreeSet<>(Arrays.asList("photo","family-photo-pair"))), "only the two actual family-photo cards in Photos");
        check(preview==4, "all four actual legacy recipe previews excluded");
        MainActivity activity = new MainActivity();
        java.lang.reflect.Field stateField = MainActivity.class.getDeclaredField("state"); stateField.setAccessible(true); stateField.set(activity, fixture);
        java.lang.reflect.Method select = MainActivity.class.getDeclaredMethod("selectDeck"); select.setAccessible(true); select.invoke(activity);
        java.lang.reflect.Field selectedCards = MainActivity.class.getDeclaredField("cards"); selectedCards.setAccessible(true);
        check(((JSONArray)selectedCards.get(activity)).length() == 2, "production photo selection contains exactly two photos");
        java.lang.reflect.Method legacy = MainActivity.class.getDeclaredMethod("savedRecipePreviews"); legacy.setAccessible(true);
        check(((JSONArray)legacy.invoke(activity)).length() == 4, "production Cookbook retains all four saved previews");
        java.lang.reflect.Field tab = MainActivity.class.getDeclaredField("tab"); tab.setAccessible(true); tab.set(activity, "Meal Plan"); select.invoke(activity);
        check(((JSONArray)selectedCards.get(activity)).length() == 0, "previews do not become an unaccepted Meal Plan");
        java.lang.reflect.Field worker = MainActivity.class.getDeclaredField("worker"); worker.setAccessible(true); ((java.util.concurrent.ExecutorService)worker.get(activity)).shutdownNow();
        System.out.println("PASS actual fifty-title searches, " + unique.size() + " categories, combined filters, empty results and two-photo/four-preview classification");
    }
}
