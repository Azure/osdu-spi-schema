// Copyright © Microsoft Corporation
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package org.opengroup.osdu.schema.provider.azure.impl.schemainfostore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.azure.core.util.Context;
import com.azure.cosmos.CosmosClient;
import com.azure.cosmos.CosmosContainer;
import com.azure.cosmos.CosmosDatabase;
import com.azure.cosmos.CosmosException;
import com.azure.cosmos.models.CosmosItemRequestOptions;
import com.azure.cosmos.models.CosmosItemResponse;
import com.azure.cosmos.models.CosmosPatchItemRequestOptions;
import com.azure.cosmos.models.PartitionKey;
import com.azure.cosmos.models.SqlParameter;
import com.azure.cosmos.models.SqlQuerySpec;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.models.BlobErrorCode;
import com.azure.storage.blob.models.BlobProperties;
import com.azure.storage.blob.models.BlobRequestConditions;
import com.azure.storage.blob.models.BlobStorageException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.opengroup.osdu.azure.blobstorage.BlobStore;
import org.opengroup.osdu.azure.blobstorage.IBlobServiceClientFactory;
import org.opengroup.osdu.azure.cosmosdb.CosmosStore;
import org.opengroup.osdu.azure.cosmosdb.ICosmosClientFactory;
import org.opengroup.osdu.core.common.feature.IFeatureFlag;
import org.opengroup.osdu.core.common.logging.JaxRsDpsLog;
import org.opengroup.osdu.core.common.model.http.AppException;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.core.common.model.tenant.TenantInfo;
import org.opengroup.osdu.core.common.provider.interfaces.ITenantFactory;
import org.opengroup.osdu.schema.azure.definitions.FlattenedSchemaInfo;
import org.opengroup.osdu.schema.azure.definitions.SchemaInfoDoc;
import org.opengroup.osdu.schema.azure.di.CosmosContainerConfig;
import org.opengroup.osdu.schema.azure.di.SystemResourceConfig;
import org.opengroup.osdu.schema.azure.impl.schemainfostore.AzureSchemaInfoStore;
import org.opengroup.osdu.schema.azure.impl.schemastore.AzureSchemaStore;
import org.opengroup.osdu.schema.constants.SchemaConstants;
import org.opengroup.osdu.schema.enums.SchemaScope;
import org.opengroup.osdu.schema.enums.SchemaStatus;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.BadRequestException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaIdentity;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaRequest;
import org.opengroup.osdu.schema.provider.interfaces.schemainfostore.ISchemaInfoStore.DeleteCleanup;
import org.springframework.test.util.ReflectionTestUtils;

@RunWith(MockitoJUnitRunner.Silent.class)
public class AzureSchemaDeleteTest {

    private static final String PARTITION = "opendes";
    private static final String DB = "osdu-db";
    private static final String SYSTEM_DB = "osdu-system-db";
    private static final String COLLECTION = "SchemaInfo";
    private static final String SCHEMA_ID = "os:wks:well:1.1.1";
    private static final String REPLACEMENT_ID = "os:wks:well:1.2.0";
    private static final String ITEM_ID = PARTITION + ":" + SCHEMA_ID;
    private static final String KEY = "os:wks:well:1";
    private static final String FILE_ETAG = "file-v1";
    private static final String ITEM_ETAG = "item-v2";

    @Mock
    private CosmosStore cosmosStore;
    @Mock
    private ICosmosClientFactory cosmosClientFactory;
    @Mock
    private ITenantFactory tenantFactory;
    @Mock
    private DpsHeaders headers;
    @Mock
    private SystemResourceConfig systemResourceConfig;
    @Mock
    private IFeatureFlag featureFlag;
    @Mock
    private JaxRsDpsLog log;
    @Mock
    private BlobStore blobStore;
    @Mock
    private IBlobServiceClientFactory blobServiceClientFactory;
    @Mock
    private CosmosContainerConfig containerConfig;
    @Mock
    private CosmosContainer container;
    @Mock
    private CosmosContainer systemContainer;
    @Mock
    private BlobClient file;
    @Mock
    private BlobClient systemFile;
    @Mock
    private DeleteCleanup cleanup;
    @InjectMocks
    private AzureSchemaStore schemaStore;
    @InjectMocks
    private AzureSchemaInfoStore schemaInfoStore;

    @Before
    public void setUp() {
        ReflectionTestUtils.setField(schemaInfoStore, "schemaStore", schemaStore);
        ReflectionTestUtils.setField(schemaInfoStore, "cosmosDBName", DB);
        ReflectionTestUtils.setField(schemaInfoStore, "schemaInfoContainer", COLLECTION);
        when(headers.getPartitionId()).thenReturn(PARTITION);
        when(systemResourceConfig.getCosmosDatabase()).thenReturn(SYSTEM_DB);
        when(systemResourceConfig.getStorageContainerName()).thenReturn("system");
        when(containerConfig.containerName()).thenReturn("opendes");

        CosmosClient client = cosmosClient(DB, container);
        when(cosmosClientFactory.getClient(PARTITION)).thenReturn(client);
        CosmosClient systemClient = cosmosClient(SYSTEM_DB, systemContainer);
        when(cosmosClientFactory.getSystemClient()).thenReturn(systemClient);

        BlobServiceClient blobs = blobServiceClient("opendes", ITEM_ID + ".json", file);
        when(blobServiceClientFactory.getBlobServiceClient(PARTITION)).thenReturn(blobs);
        BlobServiceClient systemBlobs = blobServiceClient("system", SCHEMA_ID + ".json", systemFile);
        when(blobServiceClientFactory.getSystemBlobServiceClient()).thenReturn(systemBlobs);

        fileHasETag(file);
        fileHasETag(systemFile);
        patchSucceeds(container);
        patchSucceeds(systemContainer);
    }

    @Test
    public void mark_onlyAppliesToAnUnmarkedInternalDevelopmentSchema() throws Exception {
        assertTrue(schemaInfoStore.markDevelopmentSchemaForDeletion(SCHEMA_ID));

        assertEquals("FROM c WHERE c.flattenedSchemaInfo.status = 'DEVELOPMENT'"
                + " AND NOT IS_DEFINED(c.flattenedSchemaInfo.deletePending)"
                + " AND c.flattenedSchemaInfo.scope = 'INTERNAL'", patchCondition(container, ITEM_ID));
    }

    @Test
    public void markSystem_onlyAppliesToAnUnmarkedDevelopmentSchema() throws Exception {
        assertTrue(schemaInfoStore.markDevelopmentSystemSchemaForDeletion(SCHEMA_ID));

        assertEquals("FROM c WHERE c.flattenedSchemaInfo.status = 'DEVELOPMENT'"
                + " AND NOT IS_DEFINED(c.flattenedSchemaInfo.deletePending)", patchCondition(systemContainer, SCHEMA_ID));
    }

    @Test
    public void mark_returnsFalse_whenSchemaWasPublishedOrDeletedFirst() throws Exception {
        patchFails(container, 412);
        assertFalse(schemaInfoStore.markDevelopmentSchemaForDeletion(SCHEMA_ID));

        patchFails(container, 404);
        assertFalse(schemaInfoStore.markDevelopmentSchemaForDeletion(SCHEMA_ID));
    }

    @Test
    public void mark_fails_onAnyOtherCosmosError() {
        patchFails(container, 503);
        assertThrows(ApplicationException.class, () -> schemaInfoStore.markDevelopmentSchemaForDeletion(SCHEMA_ID));
    }

    @Test
    public void completeDelete_removesOnlyTheFileAndItemItSaw() throws Exception {
        assertTrue(completeDelete(false));

        assertEquals("FROM c WHERE c.flattenedSchemaInfo.deletePending = true", patchCondition(container, ITEM_ID));
        assertEquals(FILE_ETAG, fileDeleteCondition(file));
        assertEquals(ITEM_ETAG, itemDeleteCondition(container, ITEM_ID));
        verify(cleanup).run();
    }

    @Test
    public void completeSystemDelete_removesOnlyTheFileAndItemItSaw() throws Exception {
        assertTrue(completeDelete(true));

        assertEquals(FILE_ETAG, fileDeleteCondition(systemFile));
        assertEquals(ITEM_ETAG, itemDeleteCondition(systemContainer, SCHEMA_ID));
    }

    @Test
    public void completeDelete_returnsFalseAndRemovesNothing_whenNoMarkIsThere() throws Exception {
        patchFails(container, 412);

        assertFalse(completeDelete(false));

        verify(cleanup, never()).run();
        verifyFileNotDeleted();
        verifyItemNotDeleted();
    }

    @Test
    public void completeDelete_finishes_whenFileIsAlreadyGone() throws Exception {
        fileReadFails(404, BlobErrorCode.BLOB_NOT_FOUND);

        assertTrue(completeDelete(false));

        // A file that shows up after this point belongs to a newer schema.
        verifyFileNotDeleted();
        verify(blobStore, never()).deleteFromStorageContainer(any(), any(), any());
        assertEquals(ITEM_ETAG, itemDeleteCondition(container, ITEM_ID));
    }

    @Test
    public void completeDelete_finishes_whenAnotherRequestRemovedTheFileOrItemFirst() throws Exception {
        fileDeleteFails(404, BlobErrorCode.BLOB_NOT_FOUND);
        itemDeleteFails(404);

        assertTrue(completeDelete(false));
    }

    @Test
    public void completeDelete_keepsTheItem_whenFileBelongsToANewerSchema() throws Exception {
        fileDeleteFails(412, BlobErrorCode.CONDITION_NOT_MET);

        assertThrows(ApplicationException.class, () -> completeDelete(false));

        verifyItemNotDeleted();
    }

    @Test
    public void completeDelete_fails_whenItemChangedAfterTheMark() {
        itemDeleteFails(412);
        assertThrows(ApplicationException.class, () -> completeDelete(false));
    }

    @Test
    public void completeDelete_canBeSentAgain_afterTheItemDeleteFailed() throws Exception {
        itemDeleteFails(503);
        assertThrows(ApplicationException.class, () -> completeDelete(false));

        fileReadFails(404, BlobErrorCode.BLOB_NOT_FOUND);
        doReturn(null).when(container).deleteItem(anyString(), any(PartitionKey.class), any());
        assertTrue(completeDelete(false));
    }

    @Test
    public void completeDelete_removesNothing_whenFileCannotBeRead() {
        fileReadFails(503, BlobErrorCode.SERVER_BUSY);

        assertThrows(ApplicationException.class, () -> completeDelete(false));

        verify(container, never()).patchItem(anyString(), any(), any(), any(), any());
    }

    @Test
    public void cleanupAfterAFailedCreate_stillMakesThePlainDelete_evenAfterAFailedPendingDelete() throws Exception {
        fileDeleteFails(503, BlobErrorCode.SERVER_BUSY);
        assertThrows(ApplicationException.class, () -> completeDelete(false));
        when(blobStore.deleteFromStorageContainer(PARTITION, ITEM_ID + ".json", "opendes")).thenReturn(true);

        assertTrue(schemaStore.cleanSchemaProject(SCHEMA_ID));

        verify(blobStore).deleteFromStorageContainer(PARTITION, ITEM_ID + ".json", "opendes");
    }

    @Test
    public void markedSchema_isHiddenFromEveryRead() throws Exception {
        storeItem(SCHEMA_ID, item(SCHEMA_ID, true));
        List<SchemaInfoDoc> items = List.of(item(SCHEMA_ID, true), item("os:wks:well:1.0.0", false));
        when(cosmosStore.queryItems(eq(PARTITION), any(), any(), any(), any(), eq(SchemaInfoDoc.class))).thenReturn(items);
        when(cosmosStore.queryItems(eq(SYSTEM_DB), any(), any(), any(), eq(SchemaInfoDoc.class))).thenReturn(items);
        QueryParams everything = QueryParams.builder().limit(100).offset(0).build();

        assertThrows(NotFoundException.class, () -> schemaInfoStore.getSchemaInfo(SCHEMA_ID));
        assertThrows(NotFoundException.class, () -> schemaInfoStore.getSystemSchemaInfo(SCHEMA_ID));
        assertEquals(List.of("os:wks:well:1.0.0"), ids(schemaInfoStore.getSchemaInfoList(everything, PARTITION)));
        assertEquals(List.of("os:wks:well:1.0.0"), ids(schemaInfoStore.getSystemSchemaInfoList(everything)));
        assertEquals("schema of os:wks:well:1.0.0",
                schemaInfoStore.getLatestMinorVerSchema(request(SCHEMA_ID, null).getSchemaInfo()));
    }

    @Test
    public void markedSchema_keepsItsIdTaken() throws Exception {
        storeItem(SCHEMA_ID, item(SCHEMA_ID, true));

        assertFalse(schemaInfoStore.isUnique(SCHEMA_ID, PARTITION));
        assertFalse(schemaInfoStore.isUniqueSystemSchema(SCHEMA_ID));
    }

    @Test
    public void markedSchema_cannotBeNamedInSupersededBy() {
        storeItem(REPLACEMENT_ID, item(REPLACEMENT_ID, true));

        assertThrows(BadRequestException.class, () -> schemaInfoStore.createSchemaInfo(request(SCHEMA_ID, REPLACEMENT_ID)));
        assertThrows(BadRequestException.class, () -> schemaInfoStore.updateSystemSchemaInfo(request(SCHEMA_ID, REPLACEMENT_ID)));
    }

    @Test
    public void update_onlySavesOverAnUnmarkedDevelopmentSchema_whenDeleteIsOn() throws Exception {
        deleteIsOn();

        schemaInfoStore.updateSchemaInfo(request(SCHEMA_ID, null));
        schemaInfoStore.updateSystemSchemaInfo(request(SCHEMA_ID, null));

        String condition = "FROM c WHERE c.flattenedSchemaInfo.status = 'DEVELOPMENT'"
                + " AND NOT IS_DEFINED(c.flattenedSchemaInfo.deletePending)";
        assertEquals(condition, patchCondition(container, ITEM_ID));
        assertEquals(condition, patchCondition(systemContainer, SCHEMA_ID));
        verify(cosmosStore, never()).upsertItem(any(), any(), any(), any(), any());
        verify(cosmosStore, never()).upsertItem(any(), any(), any(), any());
    }

    @Test
    public void update_isRefused_whenTheSchemaWasMarkedOrPublishedFirst() {
        deleteIsOn();
        patchFails(container, 412);

        assertThrows(BadRequestException.class, () -> schemaInfoStore.updateSchemaInfo(request(SCHEMA_ID, null)));
    }

    @Test
    public void update_makesTheSamePlainUpsert_whenDeleteIsOff() throws Exception {
        ArgumentCaptor<SchemaInfoDoc> saved = ArgumentCaptor.forClass(SchemaInfoDoc.class);

        schemaInfoStore.updateSchemaInfo(request(SCHEMA_ID, null));
        schemaInfoStore.updateSystemSchemaInfo(request(SCHEMA_ID, null));

        verify(cosmosStore).upsertItem(eq(PARTITION), eq(DB), eq(COLLECTION), eq(KEY), saved.capture());
        verify(cosmosStore).upsertItem(eq(SYSTEM_DB), eq(COLLECTION), eq(KEY), saved.capture());
        verify(container, never()).patchItem(anyString(), any(), any(), any(), any());
        for (SchemaInfoDoc item : saved.getAllValues()) {
            assertFalse(new ObjectMapper().writeValueAsString(item).contains("deletePending"));
        }
    }

    @Test
    public void findReferences_matchesExactRefsInThePartition() throws Exception {
        ArgumentCaptor<SqlQuerySpec> query = ArgumentCaptor.forClass(SqlQuerySpec.class);
        when(cosmosStore.queryItems(eq(PARTITION), eq(DB), eq(COLLECTION), query.capture(), any(), eq(FlattenedSchemaInfo.class)))
                .thenReturn(List.of(reference("a:b:c:1.0.0")));

        assertEquals(List.of("a:b:c:1.0.0"), schemaInfoStore.findSchemaIdsReferencing(SCHEMA_ID));

        assertEquals(List.of(SCHEMA_ID, "\"$ref\":\"" + SCHEMA_ID + "\"", "\"$ref\":\"#/definitions/" + SCHEMA_ID + "\""),
                query.getValue().getParameters().stream().map(AzureSchemaDeleteTest::value).collect(Collectors.toList()));
        assertTrue(query.getValue().getQueryText().contains("NOT IS_DEFINED(c.flattenedSchemaInfo.deletePending)"));
    }

    @Test
    public void findSystemReferences_searchesEveryStoreAndListsEachIdOnce() throws Exception {
        partitionsAre("one", "two");
        when(cosmosStore.queryItems(eq(SYSTEM_DB), eq(COLLECTION), any(), any(), eq(FlattenedSchemaInfo.class)))
                .thenReturn(List.of(reference("a:b:shared:1.0.0")));
        when(cosmosStore.queryItems(eq("one"), any(), any(), any(), any(), eq(FlattenedSchemaInfo.class)))
                .thenReturn(List.of(reference("a:b:c:1.0.0")));
        when(cosmosStore.queryItems(eq("two"), any(), any(), any(), any(), eq(FlattenedSchemaInfo.class)))
                .thenReturn(List.of(reference("a:b:c:1.0.0"), reference("a:b:d:1.0.0")));

        assertEquals(List.of("a:b:shared:1.0.0", "a:b:c:1.0.0", "a:b:d:1.0.0"),
                schemaInfoStore.findSystemSchemaIdsReferencing(SCHEMA_ID));
    }

    @Test
    public void findSystemReferences_fails_whenAnyPartitionCannotBeRead() {
        partitionsAre("one", "two");
        when(cosmosStore.queryItems(eq("two"), any(), any(), any(), any(), eq(FlattenedSchemaInfo.class)))
                .thenThrow(new AppException(404, "error", "error"));
        assertThrows(ApplicationException.class, () -> schemaInfoStore.findSystemSchemaIdsReferencing(SCHEMA_ID));

        when(tenantFactory.listTenantInfo()).thenThrow(new AppException(503, "error", "error"));
        assertThrows(ApplicationException.class, () -> schemaInfoStore.findSystemSchemaIdsReferencing(SCHEMA_ID));
    }

    private boolean completeDelete(boolean system) throws ApplicationException {
        return schemaInfoStore.completePendingDelete(SCHEMA_ID, system, () -> {
            assertTrue(system ? schemaStore.cleanSystemSchemaProject(SCHEMA_ID) : schemaStore.cleanSchemaProject(SCHEMA_ID));
            cleanup.run();
        });
    }

    private void deleteIsOn() {
        when(featureFlag.isFeatureEnabled(SchemaConstants.SCHEMA_DELETE_FEATURE_NAME)).thenReturn(true);
    }

    private void partitionsAre(String... names) {
        when(tenantFactory.listTenantInfo()).thenReturn(List.of(names).stream().map(name -> {
            TenantInfo tenant = new TenantInfo();
            tenant.setName(name);
            return tenant;
        }).collect(Collectors.toList()));
    }

    private void storeItem(String schemaId, SchemaInfoDoc item) {
        when(cosmosStore.findItem(PARTITION, DB, COLLECTION, PARTITION + ":" + schemaId, KEY, SchemaInfoDoc.class))
                .thenReturn(Optional.of(item));
        when(cosmosStore.findItem(SYSTEM_DB, COLLECTION, schemaId, KEY, SchemaInfoDoc.class)).thenReturn(Optional.of(item));
    }

    private static CosmosClient cosmosClient(String database, CosmosContainer container) {
        CosmosClient client = mock(CosmosClient.class);
        CosmosDatabase db = mock(CosmosDatabase.class);
        when(client.getDatabase(database)).thenReturn(db);
        when(db.getContainer(COLLECTION)).thenReturn(container);
        return client;
    }

    private static BlobServiceClient blobServiceClient(String containerName, String fileName, BlobClient file) {
        BlobServiceClient client = mock(BlobServiceClient.class);
        BlobContainerClient blobContainer = mock(BlobContainerClient.class);
        when(client.getBlobContainerClient(containerName)).thenReturn(blobContainer);
        when(blobContainer.getBlobClient(fileName)).thenReturn(file);
        return client;
    }

    private static void fileHasETag(BlobClient file) {
        BlobProperties properties = mock(BlobProperties.class);
        when(properties.getETag()).thenReturn(FILE_ETAG);
        when(file.getProperties()).thenReturn(properties);
    }

    @SuppressWarnings("unchecked")
    private static void patchSucceeds(CosmosContainer container) {
        CosmosItemResponse<SchemaInfoDoc> response = mock(CosmosItemResponse.class);
        when(response.getETag()).thenReturn(ITEM_ETAG);
        when(container.patchItem(anyString(), any(PartitionKey.class), any(), any(), eq(SchemaInfoDoc.class))).thenReturn(response);
    }

    private static void patchFails(CosmosContainer container, int status) {
        CosmosException error = cosmosError(status);
        doThrow(error).when(container).patchItem(anyString(), any(PartitionKey.class), any(), any(), any());
    }

    private void fileReadFails(int status, BlobErrorCode code) {
        BlobStorageException error = blobError(status, code);
        when(file.getProperties()).thenThrow(error);
    }

    private void fileDeleteFails(int status, BlobErrorCode code) {
        BlobStorageException error = blobError(status, code);
        when(file.deleteWithResponse(any(), any(), any(), any())).thenThrow(error);
    }

    private void itemDeleteFails(int status) {
        CosmosException error = cosmosError(status);
        when(container.deleteItem(anyString(), any(PartitionKey.class), any())).thenThrow(error);
    }

    private static CosmosException cosmosError(int status) {
        CosmosException error = mock(CosmosException.class);
        when(error.getStatusCode()).thenReturn(status);
        return error;
    }

    private static BlobStorageException blobError(int status, BlobErrorCode code) {
        BlobStorageException error = mock(BlobStorageException.class);
        when(error.getStatusCode()).thenReturn(status);
        when(error.getErrorCode()).thenReturn(code);
        return error;
    }

    private static String patchCondition(CosmosContainer container, String itemId) {
        ArgumentCaptor<CosmosPatchItemRequestOptions> options = ArgumentCaptor.forClass(CosmosPatchItemRequestOptions.class);
        verify(container).patchItem(eq(itemId), eq(new PartitionKey(KEY)), any(), options.capture(), any());
        return options.getValue().getFilterPredicate();
    }

    private static String fileDeleteCondition(BlobClient file) {
        ArgumentCaptor<BlobRequestConditions> conditions = ArgumentCaptor.forClass(BlobRequestConditions.class);
        verify(file).deleteWithResponse(any(), conditions.capture(), any(), eq(Context.NONE));
        return conditions.getValue().getIfMatch();
    }

    private static String itemDeleteCondition(CosmosContainer container, String itemId) {
        ArgumentCaptor<CosmosItemRequestOptions> options = ArgumentCaptor.forClass(CosmosItemRequestOptions.class);
        verify(container).deleteItem(eq(itemId), eq(new PartitionKey(KEY)), options.capture());
        return options.getValue().getIfMatchETag();
    }

    private void verifyFileNotDeleted() {
        verify(file, never()).deleteWithResponse(any(), any(), any(), any());
    }

    private void verifyItemNotDeleted() {
        verify(container, never()).deleteItem(anyString(), any(PartitionKey.class), any());
    }

    private static Object value(SqlParameter parameter) {
        return parameter.getValue(Object.class);
    }

    private static List<String> ids(List<SchemaInfo> schemas) {
        return schemas.stream().map(schema -> schema.getSchemaIdentity().getId()).collect(Collectors.toList());
    }

    private static FlattenedSchemaInfo reference(String schemaId) {
        return FlattenedSchemaInfo.builder().id(schemaId).build();
    }

    private static SchemaInfoDoc item(String schemaId, boolean marked) {
        SchemaIdentity identity = identity(schemaId);
        return new SchemaInfoDoc(PARTITION + ":" + schemaId, KEY, FlattenedSchemaInfo.builder().id(schemaId).supersededBy("")
                .dateCreated(new Date()).authority(identity.getAuthority()).source(identity.getSource())
                .entityType(identity.getEntityType()).majorVersion(identity.getSchemaVersionMajor())
                .minorVersion(identity.getSchemaVersionMinor()).patchVersion(identity.getSchemaVersionPatch())
                .scope("INTERNAL").status("DEVELOPMENT").schema("schema of " + schemaId)
                .deletePending(marked ? true : null).build());
    }

    private static SchemaRequest request(String schemaId, String supersededBy) {
        return SchemaRequest.builder().schema("{}").schemaInfo(SchemaInfo.builder().schemaIdentity(identity(schemaId))
                .scope(SchemaScope.INTERNAL).status(SchemaStatus.DEVELOPMENT)
                .supersededBy(supersededBy == null ? null : identity(supersededBy)).build()).build();
    }

    private static SchemaIdentity identity(String schemaId) {
        String[] parts = schemaId.split("[:.]");
        return SchemaIdentity.builder().id(schemaId).authority(parts[0]).source(parts[1]).entityType(parts[2])
                .schemaVersionMajor(Long.valueOf(parts[3])).schemaVersionMinor(Long.valueOf(parts[4]))
                .schemaVersionPatch(Long.valueOf(parts[5])).build();
    }
}
