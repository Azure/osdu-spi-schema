package org.opengroup.osdu.schema.service;

import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.BadRequestException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaInfoResponse;
import org.opengroup.osdu.schema.model.SchemaReferencesResponse;
import org.opengroup.osdu.schema.model.SchemaRequest;
import org.opengroup.osdu.schema.model.SchemaUpsertResponse;

public interface ISchemaService {

	public Object getSchema(String schemaId) throws BadRequestException, NotFoundException, ApplicationException;

	SchemaInfo createSchema(SchemaRequest schemaRequest) throws ApplicationException, BadRequestException;

	SchemaInfo updateSchema(SchemaRequest schemaRequest) throws ApplicationException, BadRequestException;

	/**
	 * This method first tries to update the schema with the given schema-id. If there is no schema found,
	 * it tries to create the new schema for the given tenant.
	 *
	 * @param schemarequest
	 * @return SchemaUpsertResponse
	 * @throws ApplicationException
	 * @throws BadRequestException
	 */
	SchemaUpsertResponse upsertSchema(SchemaRequest schemaRequest) throws ApplicationException, BadRequestException;

	SchemaInfoResponse getSchemaInfoList(QueryParams queryParams) throws BadRequestException, ApplicationException;

	/**
	 * This method first tries to update the System schema with the given schema-id. If there is no schema found,
	 * it tries to create the new System schema.
	 * @param schemaRequest
	 * @return SchemaUpsertResponse
	 * @throws ApplicationException
	 * @throws BadRequestException
	 */
	SchemaUpsertResponse upsertSystemSchema(SchemaRequest schemaRequest) throws ApplicationException, BadRequestException;

	/**
	 * Deletes a tenant schema that is in DEVELOPMENT status with INTERNAL scope.
	 *
	 * @param schemaId system-defined schema id
	 */
	void deleteSchema(String schemaId) throws BadRequestException, NotFoundException, ApplicationException;

	/**
	 * Deletes a SHARED (system) schema that is in DEVELOPMENT status.
	 * Requires system-schema write authority (same as PUT /schemas/system).
	 * Refused when another system schema or a private tenant schema still {@code $ref}s the id.
	 *
	 * @param schemaId system-defined schema id
	 */
	void deleteSystemSchema(String schemaId) throws BadRequestException, NotFoundException, ApplicationException;

	/**
	 * Lists tenant-store schema ids that {@code $ref} the given schema. Does not delete.
	 *
	 * @param schemaId system-defined schema id
	 */
	SchemaReferencesResponse getSchemaReferences(String schemaId)
			throws BadRequestException, NotFoundException, ApplicationException;

	/**
	 * Lists schema ids that {@code $ref} the given system schema from the system catalog and from
	 * private tenant catalogs. Does not delete.
	 *
	 * @param schemaId system-defined schema id
	 */
	SchemaReferencesResponse getSystemSchemaReferences(String schemaId)
			throws BadRequestException, NotFoundException, ApplicationException;

}
