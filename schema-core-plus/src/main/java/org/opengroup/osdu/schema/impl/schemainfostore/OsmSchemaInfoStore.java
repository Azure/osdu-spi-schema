/*
 * Copyright 2020-2023 Google LLC
 * Copyright 2020-2023 EPAM Systems, Inc
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.opengroup.osdu.schema.impl.schemainfostore;

import static org.opengroup.osdu.core.osm.core.model.where.condition.And.and;
import static org.opengroup.osdu.core.osm.core.model.where.condition.Or.or;
import static org.opengroup.osdu.core.osm.core.model.where.predicate.Eq.eq;
import static org.opengroup.osdu.core.osm.core.model.where.predicate.Eq.ne;

import java.text.MessageFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpStatus;
import org.opengroup.osdu.core.common.logging.JaxRsDpsLog;
import org.opengroup.osdu.core.common.model.http.AppException;
import org.opengroup.osdu.core.common.model.http.DpsHeaders;
import org.opengroup.osdu.core.common.model.tenant.TenantInfo;
import org.opengroup.osdu.core.common.provider.interfaces.ITenantFactory;
import org.opengroup.osdu.core.osm.core.model.Destination;
import org.opengroup.osdu.core.osm.core.model.query.GetQuery;
import org.opengroup.osdu.core.osm.core.model.query.PatchQuery;
import org.opengroup.osdu.core.osm.core.model.where.Where;
import org.opengroup.osdu.core.osm.core.model.where.predicate.Eq;
import org.opengroup.osdu.core.osm.core.service.Context;
import org.opengroup.osdu.core.osm.core.service.Transaction;
import org.opengroup.osdu.core.osm.core.translate.TranslatorException;
import org.opengroup.osdu.core.osm.core.translate.TranslatorRuntimeException;
import org.opengroup.osdu.schema.configuration.PropertiesConfiguration;
import org.opengroup.osdu.schema.constants.SchemaConstants;
import org.opengroup.osdu.schema.destination.provider.DestinationProvider;
import org.opengroup.osdu.schema.enums.SchemaScope;
import org.opengroup.osdu.schema.enums.SchemaStatus;
import org.opengroup.osdu.schema.exceptions.ApplicationException;
import org.opengroup.osdu.schema.exceptions.BadRequestException;
import org.opengroup.osdu.schema.exceptions.NotFoundException;
import org.opengroup.osdu.schema.model.QueryParams;
import org.opengroup.osdu.schema.model.SchemaInfo;
import org.opengroup.osdu.schema.model.SchemaRequest;
import org.opengroup.osdu.schema.provider.interfaces.schemainfostore.ISchemaInfoStore;
import org.springframework.stereotype.Repository;

/**
 * Repository class to register Schema in KV store.
 */

@Repository
public class OsmSchemaInfoStore implements ISchemaInfoStore {

  private static final String SYSTEM_SCHEMA_KIND = "system_schema";
  private static final String SCHEMA_INFO_PREFIX = "schemaInfo.%s";
  private static final String SCHEMA_IDENTITY_PREFIX = String.format(SCHEMA_INFO_PREFIX,
      "schemaIdentity.%s");
  private static final String SCHEMA_ID = String.format(SCHEMA_IDENTITY_PREFIX, "id");
  private static final String SCHEMA_OSM_KIND = String.format("%s_osm",
      SchemaConstants.SCHEMA_KIND);
  private static final String SYSTEM_SCHEMA_OSM_KIND = String.format("%s_osm", SYSTEM_SCHEMA_KIND);
  private static final String SCHEMA_STATUS = String.format(SCHEMA_INFO_PREFIX,
      SchemaConstants.STATUS);
  private static final String SCHEMA_SCOPE = String.format(SCHEMA_INFO_PREFIX,
      SchemaConstants.SCOPE);
  private static final String SCHEMA = SchemaConstants.SCHEMA;
  private static final String DELETE_PENDING = "deletePending";
  /**
   * Any nested {@code $ref} under SchemaRequest.schema. Only exact matches of the raw id or
   * {@code #/definitions/{id}} are looked up; other {@code $ref} forms are intentionally
   * unsupported, see OpenAPI / ADR #128.
   */
  private static final String SCHEMA_REF = SCHEMA + ".**.\"$ref\"";
  private final DpsHeaders headers;
  private final DestinationProvider<Destination> destinationProvider;
  private final JaxRsDpsLog log;
  private final PropertiesConfiguration configuration;
  private final Context context;

  private final ITenantFactory tenantFactory;

  public OsmSchemaInfoStore(DpsHeaders headers,
      DestinationProvider<Destination> destinationProvider, JaxRsDpsLog log,
      PropertiesConfiguration configuration,
      Context context, ITenantFactory tenantFactory) {
    this.headers = headers;
    this.destinationProvider = destinationProvider;
    this.log = log;
    this.configuration = configuration;
    this.context = context;
    this.tenantFactory = tenantFactory;
  }

  /**
   * Method to get schemaInfo from KV store
   *
   * @param schemaId
   * @return schemaInfo object
   * @throws ApplicationException
   * @throws NotFoundException
   */
  @Override
  public SchemaInfo getSchemaInfo(String schemaId) throws ApplicationException, NotFoundException {
    SchemaRequest schemaRequest = context.findOne(
            buildQueryFor(getPrivateTenantDestination(this.headers.getPartitionId()),
                eq(SCHEMA_ID, schemaId)))
        .filter(request -> request.getSchemaInfo().getStatus() != null)
        .orElseThrow(() ->
            new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
    return schemaRequest.getSchemaInfo();
  }

  /**
   * Method to get System schemaInfo from KV store
   *
   * @param schemaId
   * @return schemaInfo object
   * @throws ApplicationException
   * @throws NotFoundException
   */
  @Override
  public SchemaInfo getSystemSchemaInfo(String schemaId)
      throws ApplicationException, NotFoundException {
    SchemaRequest schemaRequest = context.findOne(
            buildQueryFor(getSystemDestination(), eq(SCHEMA_ID, schemaId)))
        .filter(request -> request.getSchemaInfo().getStatus() != null)
        .orElseThrow(() ->
            new NotFoundException(SchemaConstants.SCHEMA_NOT_PRESENT));
    return schemaRequest.getSchemaInfo();
  }

  /**
   * Method to Create schema in KV store of tenantId GCP
   *
   * @param schema
   * @return schemaInfo object
   * @throws ApplicationException
   * @throws BadRequestException
   */
  @Override
  public SchemaInfo createSchemaInfo(SchemaRequest schema)
      throws ApplicationException, BadRequestException {
    try {
      Destination tenantDestination = getPrivateTenantDestination(this.headers.getPartitionId());
      enrichSchemaInfo(schema.getSchemaInfo(), tenantDestination);

      checkEntityExistence(schema, tenantDestination);

      SchemaRequest entityFromDb;
      try {
        entityFromDb = context.createAndGet(tenantDestination, schema);

        log.info(SchemaConstants.SCHEMA_INFO_CREATED);
        return entityFromDb.getSchemaInfo();
      } catch (TranslatorRuntimeException ex) {
        log.error(MessageFormat.format(SchemaConstants.OBJECT_INVALID, ex.getMessage()), ex);
        throw new ApplicationException(SchemaConstants.INVALID_INPUT, ex);
      }
    } catch (ApplicationException e) {
      throw new ApplicationException(SchemaConstants.SCHEMA_CREATION_FAILED_INVALID_OBJECT);
    }
  }

  /**
   * Method to Create System schema in google store
   *
   * @param schema
   * @return SchemaInfo object
   * @throws ApplicationException
   * @throws BadRequestException
   */
  @Override
  public SchemaInfo createSystemSchemaInfo(SchemaRequest schema)
      throws ApplicationException, BadRequestException {
    try {
      Destination systemDestination = getSystemDestination();
      enrichSchemaInfo(schema.getSchemaInfo(), systemDestination);

      checkEntityExistence(schema, systemDestination);

      SchemaRequest entityFromDb;
      try {
        entityFromDb = context.createAndGet(systemDestination, schema);
      } catch (TranslatorRuntimeException ex) {
        log.error(MessageFormat.format(SchemaConstants.OBJECT_INVALID, ex.getMessage()), ex);
        throw new ApplicationException(SchemaConstants.INVALID_INPUT, ex);
      }
      log.info(SchemaConstants.SCHEMA_INFO_CREATED);
      return entityFromDb.getSchemaInfo();
    } catch (ApplicationException e) {
      throw new ApplicationException(SchemaConstants.SCHEMA_CREATION_FAILED_INVALID_OBJECT);
    }
  }

  /**
   * Method to update schema in KV store of tenantId GCP
   *
   * @param schema
   * @return schemaInfo object
   * @throws ApplicationException
   * @throws BadRequestException
   */
  @Override
  public SchemaInfo updateSchemaInfo(SchemaRequest schema)
      throws ApplicationException, BadRequestException {
    Destination tenantDestination = getPrivateTenantDestination(this.headers.getPartitionId());
    enrichSchemaInfo(schema.getSchemaInfo(), tenantDestination);

    SchemaRequest entityFromDb;
    try {
      entityFromDb = updateActiveSchema(tenantDestination, schema);
    } catch (TranslatorRuntimeException ex) {
      log.error(SchemaConstants.OBJECT_INVALID);
      throw new ApplicationException("Invalid object, update failed", ex);
    }
    log.info(SchemaConstants.SCHEMA_INFO_UPDATED);
    return entityFromDb.getSchemaInfo();
  }

  /**
   * Method to update System schema in KV store
   *
   * @param schema
   * @return SchemaInfo object
   * @throws ApplicationException
   * @throws BadRequestException
   */
  @Override
  public SchemaInfo updateSystemSchemaInfo(SchemaRequest schema)
      throws ApplicationException, BadRequestException {
    Destination systemDestination = getSystemDestination();
    enrichSchemaInfo(schema.getSchemaInfo(), systemDestination);

    SchemaRequest entityFromDb;
    try {
      entityFromDb = updateActiveSchema(systemDestination, schema);
    } catch (TranslatorRuntimeException ex) {
      log.error(SchemaConstants.OBJECT_INVALID);
      throw new ApplicationException("Invalid object, update failed", ex);
    }
    log.info(SchemaConstants.SCHEMA_INFO_UPDATED);
    return entityFromDb.getSchemaInfo();
  }

  private SchemaRequest updateActiveSchema(Destination destination, SchemaRequest schema) {
    Where developmentSchema = and(
        eq(SCHEMA_ID, schema.getSchemaInfo().getSchemaIdentity().getId()),
        eq(SCHEMA_STATUS, SchemaStatus.DEVELOPMENT.name()));
    Transaction transaction = context.beginTransaction(destination);
    try {
      if (context.getForUpdate(buildQueryFor(destination, developmentSchema)).isEmpty()) {
        throw new BadRequestException(SchemaConstants.INVALID_SCHEMA_UPDATE);
      }
      SchemaRequest updated = context.upsertAndGet(destination, schema);
      transaction.commitIfActive();
      return updated;
    } finally {
      transaction.rollbackIfActive();
    }
  }

  /**
   * Method to clean schemaInfo in google datastore of tenantId GCP
   *
   * @param schemaId
   * @return status
   * @throws ApplicationException
   */
  @Override
  public boolean cleanSchema(String schemaId) throws ApplicationException {
    try {
      context.delete(SchemaRequest.class,
          getPrivateTenantDestination(this.headers.getPartitionId()), activeSchema(schemaId));
      return true;
    } catch (TranslatorException ex) {
      return false;
    }
  }

  /**
   * Method to clean System schemaInfo in google datastore
   *
   * @param schemaId
   * @return status
   * @throws ApplicationException
   */
  @Override
  public boolean cleanSystemSchema(String schemaId) throws ApplicationException {
    try {
      context.delete(SchemaRequest.class, getSystemDestination(), activeSchema(schemaId));
      return true;
    } catch (TranslatorException ex) {
      return false;
    }
  }

  private Where activeSchema(String schemaId) {
    return and(eq(SCHEMA_ID, schemaId), or(
        eq(SCHEMA_STATUS, SchemaStatus.DEVELOPMENT.name()),
        eq(SCHEMA_STATUS, SchemaStatus.PUBLISHED.name()),
        eq(SCHEMA_STATUS, SchemaStatus.OBSOLETE.name())));
  }

  @Override
  public boolean markDevelopmentSchemaForDeletion(String schemaId) throws ApplicationException {
    return markDevelopmentSchemaForDeletion(
        schemaId, getPrivateTenantDestination(headers.getPartitionId()), true);
  }

  @Override
  public boolean markDevelopmentSystemSchemaForDeletion(String schemaId) throws ApplicationException {
    return markDevelopmentSchemaForDeletion(schemaId, getSystemDestination(), false);
  }

  private boolean markDevelopmentSchemaForDeletion(
      String schemaId, Destination destination, boolean requireInternalScope)
      throws ApplicationException {
    Where developmentSchema = requireInternalScope
        ? and(eq(SCHEMA_ID, schemaId), eq(SCHEMA_STATUS, SchemaStatus.DEVELOPMENT.name()),
            eq(SCHEMA_SCOPE, SchemaScope.INTERNAL.name()))
        : and(eq(SCHEMA_ID, schemaId), eq(SCHEMA_STATUS, SchemaStatus.DEVELOPMENT.name()));
    // Keep the primary key reserved until cleanup and event publication succeed.
    PatchQuery<SchemaRequest> markForDeletion = PatchQuery
        .builder(SchemaRequest.class, destination, developmentSchema)
        .remove(SCHEMA_STATUS)
        .remove(SCHEMA)
        .set(DELETE_PENDING, true)
        .build();
    try {
      return context.patch(markForDeletion) > 0;
    } catch (TranslatorRuntimeException e) {
      log.error("Failed to delete schema metadata for id: " + schemaId, e);
      throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR, e);
    }
  }

  @Override
  public boolean completePendingDelete(String schemaId, boolean system, DeleteCleanup cleanup)
      throws ApplicationException {
    Destination destination = system ? getSystemDestination()
        : getPrivateTenantDestination(headers.getPartitionId());
    Where pendingDelete = and(eq(SCHEMA_ID, schemaId), eq(DELETE_PENDING, true));
    Transaction transaction = context.beginTransaction(destination);
    try {
      if (context.getForUpdate(buildQueryFor(destination, pendingDelete)).isEmpty()) {
        return false;
      }
      cleanup.run();
      context.delete(SchemaRequest.class, destination, pendingDelete);
      transaction.commitIfActive();
      return true;
    } catch (TranslatorException | TranslatorRuntimeException e) {
      throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR, e);
    } finally {
      transaction.rollbackIfActive();
    }
  }

  @Override
  public String getLatestMinorVerSchema(SchemaInfo schemaInfo) throws ApplicationException {
    GetQuery<SchemaRequest> getQuery = new GetQuery<>(SchemaRequest.class,
        getPrivateTenantDestination(this.headers.getPartitionId()),
        and(
            eq(String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.AUTHORITY),
                schemaInfo.getSchemaIdentity().getAuthority()),
            eq(String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.ENTITY_TYPE),
                schemaInfo.getSchemaIdentity().getEntityType()),
            eq(String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.MAJOR_VERSION),
                schemaInfo.getSchemaIdentity().getSchemaVersionMajor()),
            eq(String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.SOURCE),
                schemaInfo.getSchemaIdentity().getSource())
        ));

    List<SchemaRequest> results = context.getResultsAsList(getQuery);

    Iterator<SchemaRequest> result = results.iterator();

    TreeMap<Long, Object> sortedMap = new TreeMap<>(Collections.reverseOrder());
    while (result.hasNext()) {
      SchemaRequest entity = result.next();
      if (entity.getSchemaInfo().getStatus() == null) {
        continue;
      }
      sortedMap.put(
          entity.getSchemaInfo().getSchemaIdentity().getSchemaVersionMinor(),
          entity.getSchema());
    }
    if (sortedMap.size() != 0) {
      Entry<Long, Object> entry = sortedMap.firstEntry();
      return String.valueOf(entry.getValue());
    }
    return "";
  }

  @Override
  public List<SchemaInfo> getSchemaInfoList(QueryParams queryParams, String tenantId)
      throws ApplicationException {
    List<SchemaInfo> schemaList = new LinkedList<>();
    List<Eq> filterList = getFilters(queryParams);

    GetQuery<SchemaRequest>.GetQueryBuilder<SchemaRequest> queryBuilder = new GetQuery<>(
        SchemaRequest.class, this.getPrivateTenantDestination(
        headers.getPartitionId())).builder();
    if (!filterList.isEmpty()) {
      queryBuilder.where(buildFiltersFromList(filterList));
    }
    for (SchemaRequest entity : context.getResultsAsList(queryBuilder.build())) {
      if (entity.getSchemaInfo().getStatus() != null) {
        schemaList.add(entity.getSchemaInfo());
      }
    }

    return schemaList;
  }

  /**
   * Get schema info list for system schemas
   *
   * @param queryParams
   * @return
   * @throws ApplicationException
   */
  @Override
  public List<SchemaInfo> getSystemSchemaInfoList(QueryParams queryParams)
      throws ApplicationException {
    List<SchemaInfo> schemaList = new LinkedList<>();
    List<Eq> filterList = getFilters(queryParams);

    GetQuery<SchemaRequest>.GetQueryBuilder<SchemaRequest> queryBuilder = new GetQuery<>(
        SchemaRequest.class, getSystemDestination()).builder();
    if (!filterList.isEmpty()) {
      queryBuilder.where(buildFiltersFromList(filterList));
    }
    for (SchemaRequest entity : context.getResultsAsList(queryBuilder.build())) {
      if (entity.getSchemaInfo().getStatus() != null) {
        schemaList.add(entity.getSchemaInfo());
      }
    }

    return schemaList;
  }

  /**
   * Method to check whether given system schema id is unique or not in system schemas and current
   * private tenant only*
   *
   * @param schemaId
   * @param tenantId
   * @return
   */
  @Override
  public boolean isUnique(String schemaId, String tenantId) {
    try {
      GetQuery<SchemaRequest> systemSchemasQuery = buildQueryFor(getSystemDestination(),
          eq(SCHEMA_ID, schemaId));
      List<SchemaRequest> systemSchemasResult = context.getResultsAsList(systemSchemasQuery);
      if (!systemSchemasResult.isEmpty()) {
        return false;
      }
      GetQuery<SchemaRequest> privateTenantSchemasQuery =
          buildQueryFor(getPrivateTenantDestination(this.headers.getPartitionId()),
              eq(SCHEMA_ID, schemaId));
      List<SchemaRequest> privateSchemasResult = context.getResultsAsList(
          privateTenantSchemasQuery);
      if (!privateSchemasResult.isEmpty()) {
        return false;
      }
    } catch (TranslatorRuntimeException e) {
      throw new AppException(HttpStatus.SC_BAD_REQUEST, "Schema uniqueness check failed",
          String.format("Misconfigured tenant-info for %s, not possible to check schema uniqueness",
              tenantId), e);
    }
    return true;
  }

  /**
   * Method to check whether given system schema id is unique or not in system schemas and in all
   * private tenants
   *
   * @param schemaId
   * @return
   * @throws ApplicationException
   */
  @Override
  public boolean isUniqueSystemSchema(String schemaId) {
    GetQuery<SchemaRequest> systemSchemasQuery = buildQueryFor(getSystemDestination(),
        eq(SCHEMA_ID, schemaId));
    List<SchemaRequest> systemSchemasResult = context.getResultsAsList(systemSchemasQuery);
    if (!systemSchemasResult.isEmpty()) {
      return false;
    }

    List<String> privateTenantList = tenantFactory.listTenantInfo().stream()
        .map(TenantInfo::getDataPartitionId)
        .toList();

    for (String tenant : privateTenantList) {
      GetQuery<SchemaRequest> query = buildQueryFor(getPrivateTenantDestination(tenant),
          eq(SCHEMA_ID, schemaId));
      try {
        List<SchemaRequest> schemas = context.getResultsAsList(query);
        if (!schemas.isEmpty()) {
          return false;
        }
      } catch (TranslatorRuntimeException e) {
        throw new AppException(HttpStatus.SC_BAD_REQUEST, "Schema uniqueness check failed",
            String.format(
                "Misconfigured tenant-info for %s, not possible to check schema uniqueness",
                tenant), e);
      }
    }
    return true;
  }

  private Where buildFiltersFromList(List<Eq> filters) {
    return filters.size() > 1
        ? and(filters.get(0), filters.get(1), filters.toArray(filters.toArray(new Where[0])))
        : filters.get(0);

  }

  private void enrichSchemaInfo(SchemaInfo schema, Destination destination)
      throws BadRequestException {
    if (schema.getSupersededBy() != null) {
      // Pending-delete rows keep the id reserved but have no status; they are not valid targets.
      Optional<SchemaRequest> superseded =
          context.findOne(
                  buildQueryFor(destination, eq(SCHEMA_ID, schema.getSupersededBy().getId())))
              .filter(request -> request.getSchemaInfo() != null
                  && request.getSchemaInfo().getStatus() != null);

      if (schema.getSupersededBy().getId() == null
          || !superseded.isPresent()) {
        log.error(SchemaConstants.INVALID_SUPERSEDEDBY_ID);
        throw new BadRequestException(SchemaConstants.INVALID_SUPERSEDEDBY_ID);
      }
    }

    schema.setDateCreated(Date.from(Instant.now()));
    schema.setCreatedBy(headers.getUserEmail());
  }

  private List<Eq> getFilters(QueryParams queryParams) {
    List<Eq> filterList = new LinkedList<>();
    if (queryParams.getAuthority() != null) {
      filterList.add(eq(
          String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.AUTHORITY),
          queryParams.getAuthority()));
    }
    if (queryParams.getSource() != null) {
      filterList.add(eq(
          String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.SOURCE),
          queryParams.getSource()));
    }
    if (queryParams.getEntityType() != null) {
      filterList.add(eq(
          String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.ENTITY_TYPE),
          queryParams.getEntityType()));
    }
    if (queryParams.getSchemaVersionMajor() != null) {
      filterList.add(eq(
          String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.MAJOR_VERSION),
          queryParams.getSchemaVersionMajor()));
    }
    if (queryParams.getSchemaVersionMinor() != null) {
      filterList.add(eq(
          String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.MINOR_VERSION),
          queryParams.getSchemaVersionMinor()));
    }
    if (queryParams.getSchemaVersionPatch() != null) {
      filterList.add(eq(
          String.format(SCHEMA_IDENTITY_PREFIX, SchemaConstants.PATCH_VERSION),
          queryParams.getSchemaVersionPatch()));
    }
    if (queryParams.getStatus() != null) {
      filterList.add(eq(
          String.format(SCHEMA_INFO_PREFIX, SchemaConstants.STATUS),
          queryParams.getStatus().toUpperCase()));
    }
    return filterList;
  }

  /**
   * Finds tenant schemas that {@code $ref} {@code schemaId} via Postgres {@code jsonb_path_exists}
   * on OSM JSONB (no blob fetch, no in-process JSON walk).
   */
  @Override
  public List<String> findSchemaIdsReferencing(String schemaId) throws ApplicationException {
    if (StringUtils.isBlank(schemaId)) {
      return Collections.emptyList();
    }
    String partitionId = this.headers.getPartitionId();
    return findSchemaIdsReferencingInDestination(
        schemaId, partitionId, getPrivateTenantDestination(partitionId));
  }

  /**
   * Finds schemas that {@code $ref} {@code schemaId} for system DELETE / references preview:
   * system catalog first, then every private tenant catalog (same tenant walk as
   * {@link #isUniqueSystemSchema(String)}). Prevents deleting a SHARED DEVELOPMENT schema
   * that a private tenant schema still references.
   */
  @Override
  public List<String> findSystemSchemaIdsReferencing(String schemaId) throws ApplicationException {
    if (StringUtils.isBlank(schemaId)) {
      return Collections.emptyList();
    }
    Set<String> referencers = new LinkedHashSet<>(findSchemaIdsReferencingInDestination(
        schemaId, SchemaConstants.NAMESPACE, getSystemDestination()));

    List<String> privateTenantList = tenantFactory.listTenantInfo().stream()
        .map(TenantInfo::getDataPartitionId)
        .toList();
    for (String tenant : privateTenantList) {
      try {
        referencers.addAll(findSchemaIdsReferencingInDestination(
            schemaId, tenant, getPrivateTenantDestination(tenant)));
      } catch (TranslatorRuntimeException e) {
        throw new AppException(HttpStatus.SC_BAD_REQUEST, "Schema $ref check failed",
            String.format(
                "Misconfigured tenant-info for %s, not possible to check schema $ref dependents",
                tenant), e);
      }
    }
    List<String> sorted = new ArrayList<>(referencers);
    Collections.sort(sorted);
    return sorted;
  }

  private List<String> findSchemaIdsReferencingInDestination(
      String schemaId, String partitionId, Destination destination) throws ApplicationException {
    String definitionsRef = "#/" + SchemaConstants.DEFINITIONS + "/" + schemaId;
    GetQuery<SchemaRequest> referencingQuery = buildQueryFor(destination, and(
        ne(SCHEMA_ID, schemaId),
        or(eq(SCHEMA_REF, schemaId), eq(SCHEMA_REF, definitionsRef))));
    String kind = destination.getKind().getName();
    long startedNanos = System.nanoTime();
    log.debug(MessageFormat.format(
        "Schema $ref query started: target={0} partition={1} kind={2}",
        schemaId, partitionId, kind));
    List<String> referencers;
    try {
      referencers = context.getViewResultsAsList(
              referencingQuery, Collections.singletonList(SCHEMA_ID), false).stream()
          .map(view -> String.valueOf(view.get(SCHEMA_ID)))
          .sorted()
          .toList();
    } catch (TranslatorRuntimeException e) {
      log.error(MessageFormat.format(
          "Schema $ref query failed: target={0} partition={1} kind={2} elapsedMs={3} message={4}",
          schemaId, partitionId, kind, (System.nanoTime() - startedNanos) / 1_000_000L,
          e.getMessage()), e);
      throw new ApplicationException(SchemaConstants.INTERNAL_SERVER_ERROR, e);
    }
    log.debug(MessageFormat.format(
        "Schema $ref query completed: target={0} partition={1} kind={2} referencers={3}"
            + " elapsedMs={4}",
        schemaId, partitionId, kind, referencers.size(),
        (System.nanoTime() - startedNanos) / 1_000_000L));
    return referencers;
  }

  private Destination getPrivateTenantDestination(String partitionId) {
    return destinationProvider.getDestination(
        partitionId,
        partitionId,
        SCHEMA_OSM_KIND
    );
  }

  private Destination getSystemDestination() {
    return destinationProvider.getDestination(
        configuration.getSharedTenantName(),
        SchemaConstants.NAMESPACE,
        SYSTEM_SCHEMA_OSM_KIND
    );
  }

  private GetQuery<SchemaRequest> buildQueryFor(Destination destination, Where where) {
    return new GetQuery<>(SchemaRequest.class, destination, where);
  }

  private void checkEntityExistence(SchemaRequest entity, Destination destination)
      throws BadRequestException {
    SchemaRequest entityFromDb = context.getOne(buildQueryFor(destination,
        eq(SCHEMA_ID, entity.getSchemaInfo().getSchemaIdentity().getId())));
    if (ObjectUtils.isNotEmpty(entityFromDb)) {
      log.warning(SchemaConstants.SCHEMA_CREATION_FAILED);
      throw new BadRequestException(MessageFormat.format(SchemaConstants.SCHEMA_ID_EXISTS,
          entity.getSchemaInfo().getSchemaIdentity().getId()));
    }
  }

}