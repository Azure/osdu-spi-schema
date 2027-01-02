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

package org.opengroup.osdu.schema.azure.impl.schemastore;

import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.models.BlobErrorCode;
import com.azure.storage.blob.models.BlobRequestConditions;
import com.azure.storage.blob.models.BlobStorageException;
import java.util.Optional;
import org.opengroup.osdu.azure.blobstorage.BlobStore;
import org.opengroup.osdu.azure.blobstorage.IBlobServiceClientFactory;
import org.opengroup.osdu.core.common.logging.JaxRsDpsLog;
import org.opengroup.osdu.core.common.model.http.AppException;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.schema.azure.di.CosmosContainerConfig;
import org.opengroup.osdu.schema.azure.di.SystemResourceConfig;
import org.opengroup.osdu.schema.constants.SchemaConstants;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.provider.interfaces.schemainfostore.ISchemaInfoStore.DeleteCleanup;
import org.opengroup.osdu.schema.provider.interfaces.schemastore.ISchemaStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

/**
 * Repository class to to register resolved Schema in Azure storage.
 *
 *
 */
@Repository
public class AzureSchemaStore implements ISchemaStore {

    /** Set only during a pending delete, which may remove the file with this ETag, or nothing if empty. */
    private final ThreadLocal<Optional<String>> pendingDeleteFile = new ThreadLocal<>();

    @Autowired
    private DpsHeaders headers;

    @Autowired
    private BlobStore blobStore;

    @Autowired
    private IBlobServiceClientFactory blobServiceClientFactory;

    @Autowired
    private CosmosContainerConfig config;

    @Autowired
    JaxRsDpsLog log;

    @Autowired
    SystemResourceConfig systemResourceConfig;

    /**
     * Method to get schema from azure Storage given Tenant ProjectInfo
     *
     * @param dataPartitionId
     * @param filePath
     * @throws NotFoundException
     * @return schema object
     * @throws ApplicationException
     * @throws NotFoundException
     */
    @Override
    public String getSchema(String dataPartitionId, String filePath) throws ApplicationException, NotFoundException {

        filePath = dataPartitionId + ":" + filePath + SchemaConstants.JSON_EXTENSION;
        try {
            String content = null;
            content = blobStore.readFromStorageContainer(dataPartitionId, filePath, config.containerName());

            if (content != null)
                return content;
            else
                throw new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT);
        }
        catch (Exception ex) {
            throw new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT);
        }
    }

    /**
     * Method to get a system schema
     * @param filePath
     * @return
     * @throws NotFoundException
     * @throws ApplicationException
     */
    @Override
    public String getSystemSchema(String filePath) throws NotFoundException, ApplicationException {
        filePath = filePath + SchemaConstants.JSON_EXTENSION;
        try {
            String content = null;
            content = blobStore.readFromStorageContainer(filePath, systemResourceConfig.getStorageContainerName());

            if (content != null)
                return content;
            else
                throw new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT);
        }
        catch (Exception ex) {
            throw new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT);
        }
    }

    /**
     * Method to write schema to azure Storage given Tenant
     * @param filePath
     * @param content
     * @return
     * @throws ApplicationException
     */

    @Override
    public String createSchema(String filePath, String content) throws ApplicationException {

        String dataPartitionId = headers.getPartitionId();
        filePath = dataPartitionId + ":" + filePath + SchemaConstants.JSON_EXTENSION;
        try {
            blobStore.writeToStorageContainer(dataPartitionId, filePath, content, config.containerName());
            log.info(SchemaConstants.SCHEMA_CREATED);
            return filePath;
        } catch (Exception ex) {
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Method to create a system schema
     * @param filePath
     * @param content
     * @return
     * @throws ApplicationException
     */
    @Override
    public String createSystemSchema(String filePath, String content) throws ApplicationException {
        filePath = filePath + SchemaConstants.JSON_EXTENSION;
        try {
            blobStore.writeToStorageContainer(filePath, content, systemResourceConfig.getStorageContainerName());
            log.info(SchemaConstants.SCHEMA_CREATED);
            return filePath;
        } catch (Exception ex) {
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Delete a schema from azure Storage
     * @param schemaId
     * @return
     * @throws ApplicationException
     */
    @Override
    public boolean cleanSchemaProject(String schemaId) throws ApplicationException {

        String dataPartitionId = headers.getPartitionId();
        String filePath = dataPartitionId + ":" + schemaId + SchemaConstants.JSON_EXTENSION;
        if (pendingDeleteFile.get() != null) {
            return deletePendingFile(schemaId, false, pendingDeleteFile.get());
        }
        try
        {
            return blobStore.deleteFromStorageContainer(dataPartitionId, filePath, config.containerName());
        }
        catch (AppException e)
        {
            if (e.getError().getCode() == 404) {
                return true;
            }
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
        catch (Exception e)
        {
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Method to delete a system schema.
     * @param schemaId
     * @return
     * @throws ApplicationException
     */
    @Override
    public boolean cleanSystemSchemaProject(String schemaId) throws ApplicationException {
        String filePath = schemaId + SchemaConstants.JSON_EXTENSION;
        if (pendingDeleteFile.get() != null) {
            return deletePendingFile(schemaId, true, pendingDeleteFile.get());
        }
        try
        {
            return blobStore.deleteFromStorageContainer(filePath, systemResourceConfig.getStorageContainerName());
        }
        catch (AppException e)
        {
            if (e.getError().getCode() == 404) {
                return true;
            }
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
        catch (Exception e)
        {
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
    }

    /** Returns the ETag of a schema's file, or empty if there is no file. */
    public Optional<String> getFileETag(String schemaId, boolean system) throws ApplicationException {
        try {
            return Optional.of(getBlobClient(schemaId, system).getProperties().getETag());
        } catch (BlobStorageException e) {
            if (BlobErrorCode.BLOB_NOT_FOUND.equals(e.getErrorCode())) {
                return Optional.empty();
            }
            log.error("Failed to read the schema file for " + schemaId, e);
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
    }

    /** Runs the cleanup of a pending delete, which may only remove the file with this ETag. */
    public void runPendingDelete(Optional<String> fileETag, DeleteCleanup cleanup) throws ApplicationException {
        pendingDeleteFile.set(fileETag);
        try {
            cleanup.run();
        } finally {
            pendingDeleteFile.remove();
        }
    }

    private boolean deletePendingFile(String schemaId, boolean system, Optional<String> fileETag) throws ApplicationException {
        if (fileETag.isEmpty()) {
            return true;
        }
        BlobRequestConditions ifUnchanged = new BlobRequestConditions().setIfMatch(fileETag.get());
        try {
            getBlobClient(schemaId, system).deleteWithResponse(null, ifUnchanged, null, Context.NONE);
            return true;
        } catch (BlobStorageException e) {
            if (BlobErrorCode.BLOB_NOT_FOUND.equals(e.getErrorCode())) {
                return true;
            }
            log.error("Failed to delete the schema file for " + schemaId, e);
            throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR);
        }
    }

    private BlobClient getBlobClient(String schemaId, boolean system) {
        String fileName = schemaId + SchemaConstants.JSON_EXTENSION;
        if (system) {
            return blobServiceClientFactory.getSystemBlobServiceClient()
                    .getBlobContainerClient(systemResourceConfig.getStorageContainerName()).getBlobClient(fileName);
        }
        String dataPartitionId = headers.getPartitionId();
        return blobServiceClientFactory.getBlobServiceClient(dataPartitionId)
                .getBlobContainerClient(config.containerName()).getBlobClient(dataPartitionId + ":" + fileName);
    }
}
