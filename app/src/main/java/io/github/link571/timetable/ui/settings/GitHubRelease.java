package io.github.link571.timetable.ui.settings;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

final class GitHubRelease {
    private static final String PROJECT = "Link571/timetable";
    static final String REPOSITORY = "https://github.com/" + PROJECT;
    static final String RELEASES = REPOSITORY + "/releases";

    enum Status { CHECKING, NEWER, CURRENT, MISSING, FAILED, LIMIT, UNKNOWN_TAG }

    final Status status;
    final String tag;

    GitHubRelease(Status status, String tag) {
        this.status = status;
        this.tag = tag;
    }

    static GitHubRelease compare(String installed, String tag) {
        String pattern = "[vV]?[0-9]{1,9}(\\.[0-9]{1,9}){1,3}";
        if (!tag.matches(pattern) || !installed.matches(pattern)) {
            return new GitHubRelease(Status.UNKNOWN_TAG, null);
        }
        String[] local = installed.replaceFirst("^[vV]", "").split("\\.");
        String[] remote = tag.replaceFirst("^[vV]", "").split("\\.");
        for (int i = 0; i < Math.max(local.length, remote.length); i++) {
            int a = i < local.length ? Integer.parseInt(local[i]) : 0;
            int b = i < remote.length ? Integer.parseInt(remote[i]) : 0;
            if (a != b) return new GitHubRelease(b > a ? Status.NEWER : Status.CURRENT, tag);
        }
        return new GitHubRelease(Status.CURRENT, tag);
    }

    static GitHubRelease latest(String installed) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(RELEASES + "/latest");
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setUseCaches(false);
            // GitHub redirects /latest to the tag of the latest published release.
            connection.setRequestMethod("HEAD");
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "Timetable-Android/" + installed);
            int code = connection.getResponseCode();
            if (code == 404) return new GitHubRelease(Status.MISSING, null);
            if (code == 403 || code == 429) return new GitHubRelease(Status.LIMIT, null);
            if (code < 300 || code >= 400) return new GitHubRelease(Status.FAILED, null);
            String location = connection.getHeaderField("Location");
            if (location == null) return new GitHubRelease(Status.FAILED, null);
            String target = new URL(url, location).toExternalForm();
            if (target.equals(RELEASES)) return new GitHubRelease(Status.MISSING, null);
            String prefix = RELEASES + "/tag/";
            if (!target.startsWith(prefix)) return new GitHubRelease(Status.UNKNOWN_TAG, null);
            return compare(installed, target.substring(prefix.length()));
        } catch (IOException | SecurityException e) {
            return new GitHubRelease(Status.FAILED, null);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
