
package org.opengroup.osdu.schema.provider.interfaces.schemainfostore;

import java.util.List;

import org.apache.commons.lang3.NotImplementedException;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.BadRequestException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaInfoPage;
import org.opengroup.osdu.schema.model.SchemaRequest;

public interface ISchemaInfoStore {

    SchemaInfo updateSchemaInfo(SchemaRequest schema) throws ApplicationException, BadRequestException;

    default SchemaInfo updateSystemSchemaInfo(SchemaRequest schema) throws ApplicationException, BadRequestException {
        throw new NotImplementedException();
    }

    SchemaInfo createSchemaInfo(SchemaRequest schema) throws ApplicationException, BadRequestException;

    default SchemaInfo createSystemSchemaInfo(SchemaRequest schema) throws ApplicationException, BadRequestException {
        throw new NotImplementedException();
    }

    SchemaInfo getSchemaInfo(String schemaId) throws ApplicationException, NotFoundException;

    default SchemaInfo getSystemSchemaInfo(String schemaId) throws ApplicationException, NotFoundException {
        throw new NotImplementedException();
    }

    String getLatestMinorVerSchema(SchemaInfo schemaInfo) throws ApplicationException;

    List<SchemaInfo> getSchemaInfoList(QueryParams queryParams, String tenantId) throws ApplicationException;

    default List<SchemaInfo> getSystemSchemaInfoList(QueryParams queryParams) throws ApplicationException {
        throw new NotImplementedException();
    }

    /**
     * Returns tenant schema infos matching {@code queryParams}, ordered by ascending dateCreated, along with
     * the total number of matches.
     * <p>
     * The result must contain at least the first {@code maxItems} matches (or all of them, if there are fewer).
     * Implementations may return more items than requested; the caller applies the final offset and limit.
     * The default implementation returns every match.
     */
    default SchemaInfoPage getSchemaInfoPage(QueryParams queryParams, String tenantId, int maxItems)
            throws ApplicationException {
        List<SchemaInfo> schemaInfos = getSchemaInfoList(queryParams, tenantId);
        return new SchemaInfoPage(schemaInfos, schemaInfos.size());
    }

    /**
     * System schema counterpart of {@link #getSchemaInfoPage(QueryParams, String, int)}, with the same contract.
     */
    default SchemaInfoPage getSystemSchemaInfoPage(QueryParams queryParams, int maxItems)
            throws ApplicationException {
        List<SchemaInfo> schemaInfos = getSystemSchemaInfoList(queryParams);
        return new SchemaInfoPage(schemaInfos, schemaInfos.size());
    }

    boolean isUnique(String schemaId, String tenantId) throws ApplicationException;

    default boolean isUniqueSystemSchema(String schemaId) throws ApplicationException {
        throw new NotImplementedException();
    }

    boolean cleanSchema(String schemaId) throws ApplicationException;

    default boolean cleanSystemSchema(String schemaId) throws ApplicationException {
        throw new NotImplementedException();
    }

    /**
     * Atomically marks tenant metadata for deletion if it still belongs to an INTERNAL DEVELOPMENT schema.
     * Returns false if no row matched.
     */
    default boolean markDevelopmentSchemaForDeletion(String schemaId) throws ApplicationException {
        throw new NotImplementedException();
    }

    /**
     * Atomically marks system metadata for deletion if the schema is still in DEVELOPMENT.
     * Returns false if no row matched.
     */
    default boolean markDevelopmentSystemSchemaForDeletion(String schemaId) throws ApplicationException {
        throw new NotImplementedException();
    }

    /** Runs pending cleanup under a per-schema lock and removes the marker on success. */
    default boolean completePendingDelete(String schemaId, boolean system, DeleteCleanup cleanup)
            throws ApplicationException {
        return false;
    }

    @FunctionalInterface
    interface DeleteCleanup {
        void run() throws ApplicationException;
    }

    /**
     * Returns ids of other schemas in the tenant catalog whose JSON body {@code $ref}s
     * {@code schemaId} (raw id or {@code #/definitions/{schemaId}}). Empty when none.
     */
    default List<String> findSchemaIdsReferencing(String schemaId) throws ApplicationException {
        throw new NotImplementedException();
    }

    /**
     * Returns ids of schemas whose JSON body {@code $ref}s {@code schemaId} (raw id or
     * {@code #/definitions/{schemaId}}) for system DELETE / references preview: other schemas in
     * the system catalog, plus private tenant catalogs that still reference the shared id.
     * Empty when none.
     */
    default List<String> findSystemSchemaIdsReferencing(String schemaId) throws ApplicationException {
        throw new NotImplementedException();
    }
}
