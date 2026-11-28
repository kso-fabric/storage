package cz.kso.fabric.storage.api;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

class ItemFilterApiTests extends ApiTestBase {

    private void tags(String id, String... values) {
        var entries = java.util.Arrays.stream(values)
                .map(v -> "{\"value\":\"" + v + "\",\"action\":\"ADD\"}")
                .toList();
        status(200, patch("/files/" + id,
                          "{\"additionalData\":{\"tags\":[" + String.join(",", entries) + "]}}"));
    }

    private String sizedFile(String name, int size) {
        return file(name, null, new byte[size]);
    }

    private String timestamp(String id, String field) {
        return status(200, get("/items/" + id)).jsonPath().getString(field);
    }

    @Test
    void listItems_NameSubstring_ReturnsCaseInsensitiveMatches() {
        dir("a-Nebula", null);
        sizedFile("b-NEBULA.fit", 1);
        dir("Galaxy", null);
        page(api().queryParam("name", "ebu").get("/items"), 0, 100, 2, 1, "a-Nebula", "b-NEBULA.fit");
    }

    @Test
    void listItems_NameWithPercent_ReturnsLiteralMatches() {
        dir("a%bc", null);
        dir("axbc", null);
        page(api().queryParam("name", "%").get("/items"), 0, 100, 1, 1, "a%bc");
    }

    @Test
    void listItems_NameWithUnderscore_ReturnsLiteralMatches() {
        dir("a_bc", null);
        dir("axbc", null);
        page(api().queryParam("name", "_").get("/items"), 0, 100, 1, 1, "a_bc");
    }

    @Test
    void listItems_NameWithBackslash_ReturnsLiteralMatches() {
        sizedFile("a\\bc", 1);
        sizedFile("abc", 1);
        page(api().queryParam("name", "\\").get("/items"), 0, 100, 1, 1, "a\\bc");
    }

    @Test
    void listItems_NameWithoutMatches_ReturnsEmptyPage() {
        dir("alpha", null);
        page(api().queryParam("name", "missing").get("/items"), 0, 100, 0, 0);
    }

    @Test
    void listItems_FileType_ReturnsOnlyFiles() {
        dir("a", null);
        sizedFile("b", 1);
        page(api().queryParam("type", "FILE").get("/items"), 0, 100, 1, 1, "b");
    }

    @Test
    void listItems_DirectoryType_ReturnsOnlyDirectories() {
        dir("a", null);
        sizedFile("b", 1);
        page(api().queryParam("type", "DIRECTORY").get("/items"), 0, 100, 1, 1, "a");
    }

    @Test
    void listItems_MinSize_ReturnsInclusiveMatches() {
        sizedFile("a", 1);
        sizedFile("b", 2);
        sizedFile("c", 3);
        page(api().queryParam("minSize", 2).get("/items"), 0, 100, 2, 1, "b", "c");
    }

    @Test
    void listItems_MaxSize_ReturnsInclusiveMatches() {
        sizedFile("a", 1);
        sizedFile("b", 2);
        sizedFile("c", 3);
        page(api().queryParam("maxSize", 2).get("/items"), 0, 100, 2, 1, "a", "b");
    }

    @Test
    void listItems_EqualSizeBounds_ReturnsExactSize() {
        sizedFile("a", 1);
        sizedFile("b", 2);
        sizedFile("c", 3);
        page(api().queryParam("minSize", 2).queryParam("maxSize", 2).get("/items"), 0, 100, 1, 1, "b");
    }

    @Test
    void listDirectories_MinSize_UsesRecursiveSize() {
        var a = dir("a", null);
        dir("b", null);
        file("x", dir("child", a), new byte[5]);
        page(api().queryParam("minSize", 5).get("/directories"), 0, 100, 1, 1, "a");
    }

    @Test
    void listItems_SingleTag_ReturnsExactMatches() {
        tags(sizedFile("a", 1), "raw");
        tags(sizedFile("b", 1), "raw2");
        tags(sizedFile("c", 1), "RAW");
        page(api().queryParam("tags", "raw").get("/items"), 0, 100, 1, 1, "a");
    }

    @Test
    void listItems_MultipleTags_RequiresAllTags() {
        tags(sizedFile("a", 1), "raw", "night", "extra");
        tags(sizedFile("b", 1), "raw");
        tags(sizedFile("c", 1), "night");
        sizedFile("d", 1);
        page(api().queryParam("tags", "raw", "night").get("/items"), 0, 100, 1, 1, "a");
    }

    @Test
    void listItems_TagPagination_CountsUniqueItems() {
        tags(sizedFile("a", 1), "raw", "night");
        tags(sizedFile("b", 1), "raw", "night");
        tags(sizedFile("c", 1), "raw");
        page(api().queryParam("tags", "raw", "night").queryParam("limit", 1).get("/items"), 0, 1, 2, 2, "a");
        page(api().queryParam("tags", "raw", "night").queryParam("limit", 1).queryParam("page", 1).get("/items"), 1, 1, 2, 2, "b");
    }

    @Test
    void listDirectories_TagFilter_ReturnsTaggedDirectories() {
        var a = dir("a", null);
        dir("b", null);
        status(200, patch("/directories/" + a, "{\"additionalData\":{\"tags\":[{\"value\":\"astro\",\"action\":\"ADD\"}]}}"));
        page(api().queryParam("tags", "astro").get("/directories"), 0, 100, 1, 1, "a");
    }

    @Test
    void listItems_CreatedFrom_IncludesBoundary() {
        var a = dir("a", null);
        var time = timestamp(a, "createdAt");
        page(api().queryParam("createdFrom", time).get("/items"), 0, 100, 1, 1, "a");
        page(api().queryParam("createdFrom", OffsetDateTime.parse(time).plusSeconds(1).toString()).get("/items"), 0, 100, 0, 0);
    }

    @Test
    void listItems_CreatedTo_IncludesBoundary() {
        var a = dir("a", null);
        var time = timestamp(a, "createdAt");
        page(api().queryParam("createdTo", time).get("/items"), 0, 100, 1, 1, "a");
        page(api().queryParam("createdTo", OffsetDateTime.parse(time).minusSeconds(1).toString()).get("/items"), 0, 100, 0, 0);
    }

    @Test
    void listItems_UpdatedFrom_IncludesBoundary() {
        var a = dir("a", null);
        var time = timestamp(a, "updatedAt");
        page(api().queryParam("updatedFrom", time).get("/items"), 0, 100, 1, 1, "a");
        page(api().queryParam("updatedFrom", OffsetDateTime.parse(time).plusSeconds(1).toString()).get("/items"), 0, 100, 0, 0);
    }

    @Test
    void listItems_UpdatedTo_IncludesBoundary() {
        var a = dir("a", null);
        var time = timestamp(a, "updatedAt");
        page(api().queryParam("updatedTo", time).get("/items"), 0, 100, 1, 1, "a");
        page(api().queryParam("updatedTo", OffsetDateTime.parse(time).minusSeconds(1).toString()).get("/items"), 0, 100, 0, 0);
    }

    @Test
    void listItems_NameDescending_ReturnsReverseOrder() {
        dir("a", null);
        dir("c", null);
        dir("b", null);
        page(api().queryParam("sort", "NAME").queryParam("order", "DESC").get("/items"), 0, 100, 3, 1, "c", "b", "a");
    }

    @Test
    void listFiles_SizeAscending_ReturnsSizeOrder() {
        sizedFile("a", 3);
        sizedFile("b", 1);
        sizedFile("c", 2);
        page(api().queryParam("sort", "SIZE").get("/files"), 0, 100, 3, 1, "b", "c", "a");
    }

    @Test
    void listFiles_SizeDescending_ReturnsReverseSizeOrder() {
        sizedFile("a", 3);
        sizedFile("b", 1);
        sizedFile("c", 2);
        page(api().queryParam("sort", "SIZE").queryParam("order", "DESC").get("/files"), 0, 100, 3, 1, "a", "c", "b");
    }

    @Test
    void listItems_TypeAscending_ReturnsTypeOrder() {
        sizedFile("a", 1);
        dir("z", null);
        page(api().queryParam("sort", "TYPE").get("/items"), 0, 100, 2, 1, "z", "a");
    }

    @Test
    void listItems_EqualSortValues_UsesAscendingUuidTieBreaker() {
        var a = sizedFile("a", 1);
        var b = sizedFile("b", 1);
        var expected = java.util.stream.Stream.of(a, b).sorted().toList();
        var result = status(200, api().queryParam("sort", "SIZE").queryParam("order", "DESC").get("/items"));
        Assertions.assertEquals(expected, result.jsonPath().getList("items.id", String.class));
    }

    @Test
    void listItems_CreatedAtDescending_ReturnsNewestFirst() {
        var a = dir("a", null);
        var b = dir("b", null);
        Assertions.assertTrue(OffsetDateTime.parse(timestamp(b, "createdAt")).isAfter(OffsetDateTime.parse(timestamp(a, "createdAt"))));
        page(api().queryParam("sort", "CREATED_AT").queryParam("order", "DESC").get("/items"), 0, 100, 2, 1, "b", "a");
    }

    @Test
    void listItems_UpdatedAtDescending_ReturnsRecentlyModifiedFirst() {
        var a = dir("a", null);
        dir("b", null);
        status(200, patch("/directories/" + a, "{\"name\":\"c\"}"));
        page(api().queryParam("sort", "UPDATED_AT").queryParam("order", "DESC").get("/items"), 0, 100, 2, 1, "c", "b");
    }

    @Test
    void listFiles_CombinedFilters_RequiresEveryCondition() {
        var parent = dir("parent", null);
        var other = dir("other", null);
        tags(file("raw-a", parent, new byte[3]), "night");
        tags(file("raw-b", parent, new byte[1]), "night");
        tags(file("raw-c", parent, new byte[3]), "day");
        tags(file("other-a", parent, new byte[3]), "night");
        tags(file("raw-d", other, new byte[3]), "night");
        page(api().queryParam("directoryId", parent).queryParam("name", "raw").queryParam("tags", "night").queryParam("minSize", 2).get("/files"), 0, 100, 1, 1, "raw-a");
    }

    @Test
    void listItems_ReversedSizeRange_ReturnsBadRequest() {
        error(400, api().queryParam("minSize", 10).queryParam("maxSize", 1).get("/items"));
    }

    @Test
    void listItems_NegativeMinSize_ReturnsBadRequest() {
        error(400, api().queryParam("minSize", -1).get("/items"));
    }

    @Test
    void listItems_NegativeMaxSize_ReturnsBadRequest() {
        error(400, api().queryParam("maxSize", -1).get("/items"));
    }

    @Test
    void listItems_ReversedCreatedRange_ReturnsBadRequest() {
        error(400, api().queryParam("createdFrom", "2026-02-01T00:00:00Z").queryParam("createdTo", "2026-01-01T00:00:00Z").get("/items"));
    }

    @Test
    void listItems_ReversedUpdatedRange_ReturnsBadRequest() {
        error(400, api().queryParam("updatedFrom", "2026-02-01T00:00:00Z").queryParam("updatedTo", "2026-01-01T00:00:00Z").get("/items"));
    }

    @Test
    void listItems_UnknownDirectory_ReturnsNotFound() {
        error(404, api().queryParam("directoryId", unknown()).get("/items"));
    }

    @Test
    void listFiles_FileAsDirectory_ReturnsNotFound() {
        error(404, api().queryParam("directoryId", sizedFile("a", 1)).get("/files"));
    }

    @Test
    void listDirectories_UnknownDirectory_ReturnsNotFound() {
        error(404, api().queryParam("directoryId", unknown()).get("/directories"));
    }
}
