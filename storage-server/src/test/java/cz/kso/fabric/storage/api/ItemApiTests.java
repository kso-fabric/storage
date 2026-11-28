package cz.kso.fabric.storage.api;

import org.junit.jupiter.api.Test;

class ItemApiTests extends ApiTestBase {

    @Test
    void listItems_MixedRoot_ReturnsBothTypes() throws Exception {
        dir("a", null);
        file("b", null, new byte[]{1});
        page(get("/items"), 0, 100, 2, 1, "a", "b");
    }

    @Test
    void listItems_ChildDirectory_ReturnsDirectChildren() throws Exception {
        var a = dir("a", null);
        var b = dir("b", a);
        file("x", b, new byte[]{1});
        page(api().queryParam("directoryId", a).get("/items"), 0, 100, 1, 1, "b");
    }

    @Test
    void listItems_PageBeyondEnd_ReturnsEmptyArray() throws Exception {
        dir("a", null);
        page(api().queryParam("page", 4).get("/items"), 4, 100, 1, 1);
    }

    @Test
    void listItems_Limit0_ReturnsBadRequest() throws Exception {
        status(400, api().queryParam("limit", 0).get("/items"));
    }

    @Test
    void listItems_Limit1001_ReturnsBadRequest() throws Exception {
        status(400, api().queryParam("limit", 1001).get("/items"));
    }

    @Test
    void listItems_PageMinus1_ReturnsBadRequest() throws Exception {
        status(400, api().queryParam("page", -1).get("/items"));
    }

    @Test
    void listItems_Directoryidinvalid_ReturnsBadRequest() throws Exception {
        status(400, api().queryParam("directoryId", "invalid").get("/items"));
    }

    @Test
    void getItem_UnknownId_ReturnsNotFound() throws Exception {
        error(404, get("/items/" + unknown()));
    }

    @Test
    void getItem_FileAndDirectory_ReturnsTypedMetadata() throws Exception {
        var a = dir("a", null);
        var b = file("b", a, new byte[]{1});
        item(status(200, get("/items/" + a)), "a", "DIRECTORY", 1);
        item(status(200, get("/items/" + b)), "b", "FILE", 1);
    }
}
