/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.sps.object.custom.storage.internal.rest.manager.v1_0;

import com.liferay.account.constants.AccountConstants;
import com.liferay.account.model.AccountEntryModel;
import com.liferay.account.service.AccountEntryLocalService;
import com.liferay.depot.service.DepotEntryLocalService;
import com.liferay.dynamic.data.mapping.expression.DDMExpressionFactory;
import com.liferay.headless.delivery.dto.v1_0.Creator;
import com.liferay.list.type.entry.util.ListTypeEntryUtil;
import com.liferay.list.type.model.ListTypeEntry;
import com.liferay.list.type.service.ListTypeEntryLocalService;
import com.liferay.object.constants.ObjectActionKeys;
import com.liferay.object.constants.ObjectFieldConstants;
import com.liferay.object.constants.ObjectFieldSettingConstants;
import com.liferay.object.field.business.type.ObjectFieldBusinessType;
import com.liferay.object.field.business.type.ObjectFieldBusinessTypeRegistry;
import com.liferay.object.field.setting.util.ObjectFieldSettingUtil;
import com.liferay.object.field.util.ObjectFieldUtil;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectField;
import com.liferay.object.rest.dto.v1_0.ListEntry;
import com.liferay.object.rest.dto.v1_0.ObjectEntry;
import com.liferay.object.rest.dto.v1_0.Status;
import com.liferay.object.rest.dto.v1_0.util.CreatorUtil;
import com.liferay.object.rest.filter.factory.FilterFactory;
import com.liferay.object.rest.manager.v1_0.BaseObjectEntryManager;
import com.liferay.object.rest.manager.v1_0.ObjectEntryManager;
import com.liferay.object.scope.ObjectScopeProvider;
import com.liferay.object.scope.ObjectScopeProviderRegistry;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.object.service.ObjectFieldLocalService;
import com.liferay.object.storage.salesforce.configuration.SalesforceConfiguration;
import com.liferay.petra.function.UnsafeTriConsumer;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.reflect.ReflectionUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.json.*;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.module.configuration.ConfigurationException;
import com.liferay.portal.kernel.search.Sort;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.InlineSQLHelper;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactory;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.security.permission.resource.ModelResourcePermission;
import com.liferay.portal.kernel.security.permission.resource.ModelResourcePermissionRegistryUtil;
import com.liferay.portal.kernel.security.permission.resource.PortletResourcePermission;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.util.*;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.vulcan.aggregation.Aggregation;
import com.liferay.portal.vulcan.dto.converter.DTOConverterContext;
import com.liferay.portal.vulcan.pagination.Page;
import com.liferay.portal.vulcan.pagination.Pagination;
import com.liferay.portal.vulcan.util.GroupUtil;
import com.liferay.portal.vulcan.util.LocalizedMapUtil;
import com.sps.object.custom.storage.constants.CustomStorageConstants;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.*;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.conn.ssl.NoopHostnameVerifier;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.ssl.SSLContexts;
import org.apache.http.util.EntityUtils;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.Base64;

/**
 * @author Guilherme Camacho
 */
@Component(
	property = "object.entry.manager.storage.type=" + CustomStorageConstants.SPS_OBJECT_CUSTOM_STORAGE,
	service = ObjectEntryManager.class
)
public class CustomObjectEntryManagerImpl
	 implements ObjectEntryManager {

	@Override
	public ObjectEntry addObjectEntry(
			DTOConverterContext dtoConverterContext,
			ObjectDefinition objectDefinition, ObjectEntry objectEntry,
			String scopeKey)
		throws Exception {

		checkPortletResourcePermission(
			ObjectActionKeys.ADD_OBJECT_ENTRY, objectDefinition, scopeKey,
			dtoConverterContext.getUser());

        JSONObject requestBody=toJSONObject(
                dtoConverterContext, objectDefinition, objectEntry,
                _getUnsafeTriConsumer(objectDefinition));

        JSONObject response= post(requestBody);
		return getObjectEntry(
			objectDefinition.getCompanyId(), dtoConverterContext,
                response.getString("id"), objectDefinition, scopeKey);
	}

	@Override
	public void deleteObjectEntry(
			long companyId, DTOConverterContext dtoConverterContext,
			String externalReferenceCode, ObjectDefinition objectDefinition,
			String scopeKey)
		throws Exception {

		checkPortletResourcePermission(
			ActionKeys.DELETE, objectDefinition, scopeKey,
			dtoConverterContext.getUser());

		delete(externalReferenceCode);
	}

	@Override
	public Page<ObjectEntry> getObjectEntries(
			long companyId, ObjectDefinition objectDefinition, String scopeKey,
			Aggregation aggregation, DTOConverterContext dtoConverterContext,
			String filterString, Pagination pagination, String search,
			Sort[] sorts)
		throws Exception {

		checkPortletResourcePermission(
			ActionKeys.VIEW, objectDefinition, scopeKey,
			dtoConverterContext.getUser());

		return _getObjectEntries(
			companyId, objectDefinition, scopeKey, dtoConverterContext,
			pagination, filterString, search, sorts);
	}

    protected void checkPortletResourcePermission(
            String actionId, ObjectDefinition objectDefinition, String scopeKey,
            User user)
            throws Exception {

        PortletResourcePermission portletResourcePermission =
                getPortletResourcePermission(objectDefinition);

        portletResourcePermission.check(
                PermissionCheckerFactoryUtil.create(user),
                getGroupId(objectDefinition, scopeKey,false), actionId);
    }
    protected long getGroupId(
            ObjectDefinition objectDefinition, String scopeKey,
            boolean useCompanyGroup) {

        ObjectScopeProvider objectScopeProvider =
                objectScopeProviderRegistry.getObjectScopeProvider(
                        objectDefinition.getScope());

        if (objectScopeProvider.isGroupAware()) {
            if (Objects.equals(objectDefinition.getScope(), "site")) {
                return GetterUtil.getLong(
                        GroupUtil.getGroupId(
                                objectDefinition.getCompanyId(), scopeKey,
                                groupLocalService));
            }

            return GetterUtil.getLong(
                    GroupUtil.getDepotGroupId(
                            scopeKey, objectDefinition.getCompanyId(),
                            depotEntryLocalService, groupLocalService));
        }

        if (useCompanyGroup) {
            try {
                Company company = companyLocalService.getCompany(
                        objectDefinition.getCompanyId());

                return company.getGroupId();
            }
            catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        }

        return 0;
    }
	@Override
	public ObjectEntry getObjectEntry(
			long companyId, DTOConverterContext dtoConverterContext,
			String externalReferenceCode, ObjectDefinition objectDefinition,
			String scopeKey)
		throws Exception {

		checkPortletResourcePermission(
			ActionKeys.VIEW, objectDefinition, scopeKey,
			dtoConverterContext.getUser());

		if (Validator.isNull(externalReferenceCode)) {
			return null;
		}
       JSONObject response= getRequest("<endpoint>/o/c/sitefeedbacks?filter=externalReferenceCode%20eq%20%27"+externalReferenceCode+"%27","");
        JSONArray jsonArray = response.getJSONArray("items");

        if(jsonArray.length()==0){
            return  new ObjectEntry();
        }
		return toObjectEntry(
			companyId, _getDateFormat(),
			dtoConverterContext, jsonArray.getJSONObject(0),objectDefinition);
	}

	@Override
	public String getStorageLabel(Locale locale) {
		return CustomStorageConstants.SPS_OBJECT_CUSTOM_STORAGE;
	}

	@Override
	public String getStorageType() {
		return CustomStorageConstants.SPS_OBJECT_CUSTOM_STORAGE;
	}

	@Override
	public ObjectEntry updateObjectEntry(
			long companyId, DTOConverterContext dtoConverterContext,
			String externalReferenceCode, ObjectDefinition objectDefinition,
			ObjectEntry objectEntry, String scopeKey)
		throws Exception {

		checkPortletResourcePermission(
			ActionKeys.UPDATE, objectDefinition, scopeKey,
			dtoConverterContext.getUser());

        patch(toJSONObject(
                dtoConverterContext, objectDefinition, objectEntry,
                _getUnsafeTriConsumer(objectDefinition)),externalReferenceCode);

		return getObjectEntry(
			companyId, dtoConverterContext, externalReferenceCode,
			objectDefinition, scopeKey);
	}

    protected com.liferay.object.rest.dto.v1_0.ObjectEntry toObjectEntry(
            long companyId, DateFormat dateFormat,
            DTOConverterContext dtoConverterContext, JSONObject jsonObject,
            ObjectDefinition objectDefinition)
    {

        ObjectEntry entry= new com.liferay.object.rest.dto.v1_0.ObjectEntry();

            entry.setActions(
                    () -> HashMapBuilder.put(
                            "delete",
                            addDeleteAction(
                                    objectDefinition, entry.getScopeKey(),
                                    dtoConverterContext.getUser())
                    ).build()
            );
        entry.setCreator(new Creator());

        try {
            entry.setDateCreated(dateFormat.parse(
                                jsonObject.getString("dateCreated")));
        } catch (Exception e) {
            _log.error("error setting created date");
        }

        try {
            entry.setDateModified(
                        () -> dateFormat.parse(
                                jsonObject.getString("dateModified")));
        } catch (Exception e) {
            _log.error(" error setting modified date ");
        }

        entry.setExternalReferenceCode(
                    () -> jsonObject.getString(

                            "externalReferenceCode"));

        entry. setProperties(
                    () -> _toProperties(
                            dtoConverterContext, jsonObject, objectDefinition,
                            objectFieldLocalService.getObjectFields(
                                    objectDefinition.getObjectDefinitionId())));

        entry.setStatus(new Status());


        return  entry;
    }

    private Map<String, Object> _toProperties(
            DTOConverterContext dtoConverterContext, JSONObject jsonObject,
            ObjectDefinition objectDefinition, List<ObjectField> objectFields)
            throws Exception {

        Map<String, Object> properties = new HashMap<>();

        for (String key : jsonObject.keySet()) {
            ObjectField objectField = _fetchObjectFieldByExternalReferenceCode(
                    key, objectFields);

            if (objectField == null) {
                continue;
            }

            if (jsonObject.isNull(key)) {
                properties.put(objectField.getName(), null);

                continue;
            }

            Object value = jsonObject.get(key);

            if (objectField.compareBusinessType(
                    ObjectFieldConstants.BUSINESS_TYPE_DATE_TIME)) {

                String pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS";

                if (StringUtil.equals(
                        ObjectFieldSettingUtil.getValue(
                                ObjectFieldSettingConstants.NAME_TIME_STORAGE,
                                objectField),
                        ObjectFieldSettingConstants.VALUE_CONVERT_TO_UTC)) {

                    pattern += "Z";
                }

                SimpleDateFormat simpleDateFormat = new SimpleDateFormat(
                        pattern);

                value = simpleDateFormat.format(
                        simpleDateFormat.parse(GetterUtil.getString(value)));
            }
            else if (objectField.compareBusinessType(
                    ObjectFieldConstants.BUSINESS_TYPE_INTEGER) ||
                    objectField.compareBusinessType(
                            ObjectFieldConstants.BUSINESS_TYPE_LONG_INTEGER)) {

                if (value instanceof BigDecimal bigDecimalValue) {

                    value = bigDecimalValue.toBigInteger();
                }
            }
            else if (objectField.compareBusinessType(
                    ObjectFieldConstants.
                            BUSINESS_TYPE_MULTISELECT_PICKLIST)) {

                value = TransformUtil.transformToList(
                        StringUtil.split(
                                GetterUtil.getString(value), StringPool.SEMICOLON),
                        listTypeEntryExternalReferenceCode -> _fetchListEntry(
                                dtoConverterContext, listTypeEntryExternalReferenceCode,
                                objectDefinition, objectField));
            }
            else if (objectField.compareBusinessType(
                    ObjectFieldConstants.BUSINESS_TYPE_PICKLIST)) {

                value = _fetchListEntry(
                        dtoConverterContext, GetterUtil.getString(value),
                        objectDefinition, objectField);
            }
            else if (objectField.compareBusinessType(
                    ObjectFieldConstants.BUSINESS_TYPE_RICH_TEXT)) {

                properties.put(
                        objectField.getName() + "RawText",
                        HtmlParserUtil.extractText(GetterUtil.getString(value)));
            }

            properties.put(objectField.getName(), value);
        }

        return properties;
    }
    private JSONObject _getObjectEntryJSONObject(String json) throws JSONException {
        JSONObject jsonObject =JSONFactoryUtil.createJSONObject(json);

        JSONObject objectEntryJSONObject = jsonObject.getJSONObject(
                "objectEntry");

        if (objectEntryJSONObject == null) {
            throw new IllegalArgumentException("Object entry is null");
        }

        return objectEntryJSONObject;
    }
    private ObjectField _fetchObjectFieldByExternalReferenceCode(
            String externalReferenceCode, List<ObjectField> objectFields) {

        for (ObjectField objectField : objectFields) {
            if (Objects.equals(
                    externalReferenceCode,
                    objectField.getName())) {

                return objectField;
            }
        }

        return null;
    }
    private ListEntry _fetchListEntry(
            DTOConverterContext dtoConverterContext, String externalReferenceCode,
            ObjectDefinition objectDefinition, ObjectField objectField) {

        ListTypeEntry listTypeEntry =
                listTypeEntryLocalService.fetchListTypeEntryByExternalReferenceCode(
                        externalReferenceCode, objectDefinition.getCompanyId(),
                        objectField.getListTypeDefinitionId());

        if (listTypeEntry == null) {
            return null;
        }

        return new ListEntry() {
            {
                setKey(listTypeEntry::getKey);
                setName(
                        () -> listTypeEntry.getName(
                                dtoConverterContext.getLocale()));
                setName_i18n(
                        () -> LocalizedMapUtil.getI18nMap(
                                dtoConverterContext.isAcceptAllLanguages(),
                                listTypeEntry.getNameMap()));
            }
        };
    }
	private String _getAccountRestrictionSOSQLString(
			long companyId, DTOConverterContext dtoConverterContext,
			ObjectDefinition objectDefinition, String scopeKey)
		throws Exception {

		if (!_inlineSQLHelper.isEnabled(
				companyId, getGroupId(objectDefinition, scopeKey,false)) ||
			!objectDefinition.isAccountEntryRestricted()) {

			return StringPool.BLANK;
		}

		ObjectField objectField = _objectFieldLocalService.getObjectField(
			objectDefinition.getAccountEntryRestrictedObjectFieldId());

		return StringBundler.concat(
			objectField.getExternalReferenceCode(), " IN ('",
			StringUtil.merge(
				TransformUtil.transform(
					_accountEntryLocalService.getUserAccountEntries(
						dtoConverterContext.getUserId(),
						AccountConstants.PARENT_ACCOUNT_ENTRY_ID_DEFAULT, null,
						AccountConstants.
							ACCOUNT_ENTRY_TYPES_DEFAULT_ALLOWED_TYPES,
						WorkflowConstants.STATUS_APPROVED, QueryUtil.ALL_POS,
						QueryUtil.ALL_POS),
					AccountEntryModel::getExternalReferenceCode),
				"', '"),
			"')");
	}

	private DateFormat _getDateFormat() {
		return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
	}



	private Page<ObjectEntry> _getObjectEntries(
			long companyId, ObjectDefinition objectDefinition, String scopeKey,
			DTOConverterContext dtoConverterContext, Pagination pagination,
			String filterString, String search, Sort[] sorts)
		throws Exception {


        JSONObject response=getRequest("<endpoint>//o/c/sitefeedbacks?page="+pagination.getPage()+"&pageSize="+pagination.getPageSize()+"&search="+search,"");


        if ((response == null) ||
			(response.length() == 0)) {

			return Page.of(Collections.emptyList());
		}

		JSONArray jsonArray = response.getJSONArray("items");
        return Page.of(
                toObjectEntries(
                        companyId, _getDateFormat(),
                         dtoConverterContext,
                        jsonArray, objectDefinition),
                pagination,
                response.getLong("totalCount"));
	}

    protected List<com.liferay.object.rest.dto.v1_0.ObjectEntry>
    toObjectEntries(
            long companyId, DateFormat dateFormat,
            DTOConverterContext dtoConverterContext, JSONArray jsonArray,
            ObjectDefinition objectDefinition)
            throws Exception {

        _log.debug("converting entries");
        return JSONUtil.toList(
                jsonArray,
                jsonObject -> toObjectEntry(
                        companyId, dateFormat,
                        dtoConverterContext, jsonObject, objectDefinition));
    }

	private UnsafeTriConsumer
		<Map<String, Object>, Object, ObjectField, Exception>
			_getUnsafeTriConsumer(ObjectDefinition objectDefinition) {

		return (map, value, objectField) -> {
			if (StringUtil.endsWith(
					objectDefinition.getExternalReferenceCode(),
					_CUSTOM_OBJECT_SUFFIX) &&
				Objects.equals(
					objectField.getObjectFieldId(),
					objectDefinition.getTitleObjectFieldId())) {

				map.put("Name", value);
			}
		};
	}

    protected JSONObject toJSONObject(
            DTOConverterContext dtoConverterContext,
            ObjectDefinition objectDefinition,
            com.liferay.object.rest.dto.v1_0.ObjectEntry objectEntry,
            UnsafeTriConsumer
                    <Map<String, Object>, Object, ObjectField, Exception>
                    unsafeTriConsumer)
            throws Exception {

        Map<String, Object> map = new HashMap<>();

        List<ObjectField> objectFields =
                objectFieldLocalService.getObjectFields(
                        objectDefinition.getObjectDefinitionId());

        Map<String, Object> properties = objectEntry.getProperties();

        for (String key : properties.keySet()) {
            ObjectField objectField = fetchObjectFieldByName(key, objectFields);

            if (objectField == null) {
                continue;
            }

            ObjectFieldBusinessType objectFieldBusinessType =
                    objectFieldBusinessTypeRegistry.getObjectFieldBusinessType(
                            objectField.getBusinessType());

            Object value = objectFieldBusinessType.getValue(
                     objectField,
                    dtoConverterContext.getUserId(), properties);

            if (objectField.compareBusinessType(
                    ObjectFieldConstants.BUSINESS_TYPE_MULTISELECT_PICKLIST)) {

                StringBundler sb = new StringBundler();

                for (String listTypeEntryKey : (List<String>)value) {
                    String listTypeEntryExternalReferenceCode =
                            ListTypeEntryUtil.getListTypeEntryExternalReferenceCode(
                                    objectField.getListTypeDefinitionId(),
                                    listTypeEntryKey);

                    if (Validator.isNull(listTypeEntryExternalReferenceCode)) {
                        continue;
                    }

                    sb.append(listTypeEntryExternalReferenceCode);
                    sb.append(StringPool.SEMICOLON);
                }

                if (sb.index() > 1) {
                    sb.setIndex(sb.index() - 1);
                }

                value = sb.toString();
            }
            else if (objectField.compareBusinessType(
                    ObjectFieldConstants.BUSINESS_TYPE_PICKLIST)) {

                value = ListTypeEntryUtil.getListTypeEntryExternalReferenceCode(
                        objectField.getListTypeDefinitionId(),
                        GetterUtil.getString(value));
            }

            map.put(
                    objectField.getName(),
                    Objects.equals(value, StringPool.BLANK) ? null : value);

            unsafeTriConsumer.accept(map, value, objectField);
        }

        return jsonFactory.createJSONObject(jsonFactory.looseSerialize(map));
    }

    protected ObjectField fetchObjectFieldByName(
            String name, List<ObjectField> objectFields) {

        for (ObjectField objectField : objectFields) {
            if (Objects.equals(name, objectField.getName())) {
                return objectField;
            }
        }

        return null;
    }
	private static final String _CUSTOM_OBJECT_SUFFIX = "__c";

	private static final Log _log = LogFactoryUtil.getLog(
		CustomObjectEntryManagerImpl.class);

	@Reference
	private AccountEntryLocalService _accountEntryLocalService;

	@Reference
	private ConfigurationProvider _configurationProvider;

	private final Map<String, String> _defaultObjectFieldNamesToJSONObjectKeys =
		HashMapBuilder.put(
			"createDate", "CreatedDate"
		).put(
			"creator", "OwnerId"
		).put(
			"externalReferenceCode", "Id"
		).put(
			"id", "Id"
		).put(
			"modifiedDate", "LastModifiedDate"
		).put(
			"userName", "OwnerId"
		).build();

	@Reference(
		target = "(filter.factory.key=" + CustomStorageConstants.SPS_OBJECT_CUSTOM_STORAGE + ")"
	)
	private FilterFactory<String> _filterFactory;

	@Reference
	private InlineSQLHelper _inlineSQLHelper;



	@Reference
	private ObjectFieldLocalService _objectFieldLocalService;

    private JSONObject getRequest(String url,String bearerToken){

        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(
                // You'd typically use the system default SSLContext here
                SSLContexts.createDefault(),
                // Use the verifier that allows all hostnames
                NoopHostnameVerifier.INSTANCE
        );
        HttpClient client = HttpClientBuilder.create().setSSLSocketFactory(sslsf).build();
        try {
            URIBuilder ub = new URIBuilder(url);
            HttpGet postURL = new HttpGet(ub.toString());
            _log.debug("Post AuthCheck URL code= " + postURL);


            String encoding = Base64.getEncoder().encodeToString(("test:test").getBytes());
            postURL.setHeader(HttpHeaders.ACCEPT, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.CONTENT_TYPE, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.AUTHORIZATION,"Basic " + encoding);


            HttpResponse httpResponse = client.execute(postURL);
            HttpEntity entity = httpResponse.getEntity();
            String responseString = EntityUtils.toString(entity, StandardCharsets.UTF_8);
            _log.debug("create AuthCheck Response Sucess:: " + responseString);
            return JSONFactoryUtil.createJSONObject(responseString);
        }catch (Exception e){
            _log.error(e.getMessage());

        }
        return JSONFactoryUtil.createJSONObject();
    }
    private JSONObject post(JSONObject requestBody){
        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(
                // You'd typically use the system default SSLContext here
                SSLContexts.createDefault(),
                // Use the verifier that allows all hostnames
                NoopHostnameVerifier.INSTANCE
        );
        HttpClient client = HttpClientBuilder.create().setSSLSocketFactory(sslsf).build();
        try {
            URIBuilder ub = new URIBuilder("<endpoint>/o/c/sitefeedbacks");
            HttpPost postURL = new HttpPost(ub.toString());
            _log.debug("Post AuthCheck URL code= " + postURL);

            StringEntity jsonparam = new StringEntity(requestBody.toString());
            _log.error("requestBody :: "+requestBody);
            jsonparam.setChunked(true);
            postURL.setEntity(jsonparam);
            String encoding = Base64.getEncoder().encodeToString(("test:test").getBytes());
            postURL.setHeader(HttpHeaders.ACCEPT, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.CONTENT_TYPE, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.AUTHORIZATION,"Basic " + encoding);


            HttpResponse httpResponse = client.execute(postURL);
            HttpEntity entity = httpResponse.getEntity();
            String responseString = EntityUtils.toString(entity, StandardCharsets.UTF_8);
            _log.debug("create AuthCheck Response Sucess:: " + responseString);
            return jsonFactory.createJSONObject(responseString);
        }catch (Exception e){
            _log.error(e.getMessage());

        }
        return jsonFactory.createJSONObject();
    }
    private void patch(JSONObject requestBody,String erc){
        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(
                // You'd typically use the system default SSLContext here
                SSLContexts.createDefault(),
                // Use the verifier that allows all hostnames
                NoopHostnameVerifier.INSTANCE
        );
        HttpClient client = HttpClientBuilder.create().setSSLSocketFactory(sslsf).build();
        try {
            URIBuilder ub = new URIBuilder("<endpoint>//o/c/sitefeedbacks/by-external-reference-code/"+erc);
            HttpPatch postURL = new HttpPatch(ub.toString());
            _log.debug("Post AuthCheck URL code= " + postURL);

            StringEntity jsonparam = new StringEntity(requestBody.toString());
            _log.error("requestBody :: "+requestBody);
            jsonparam.setChunked(true);
            postURL.setEntity(jsonparam);
            String encoding = Base64.getEncoder().encodeToString(("test:test").getBytes());
            postURL.setHeader(HttpHeaders.ACCEPT, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.CONTENT_TYPE, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.AUTHORIZATION,"Basic " + encoding);


            HttpResponse httpResponse = client.execute(postURL);
            HttpEntity entity = httpResponse.getEntity();
            String responseString = EntityUtils.toString(entity, StandardCharsets.UTF_8);
            _log.debug("create AuthCheck Response Sucess:: " + responseString);
        }catch (Exception e){
            _log.error(e.getMessage());

        }
    }
    private void delete(String erc){
        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(
                // You'd typically use the system default SSLContext here
                SSLContexts.createDefault(),
                // Use the verifier that allows all hostnames
                NoopHostnameVerifier.INSTANCE
        );
        HttpClient client = HttpClientBuilder.create().setSSLSocketFactory(sslsf).build();
        try {
            URIBuilder ub = new URIBuilder("<endpoint>/o/c/sitefeedbacks/by-external-reference-code/"+erc);
            HttpDelete postURL = new HttpDelete(ub.toString());
            _log.debug("Post AuthCheck URL code= " + postURL);

            String encoding = Base64.getEncoder().encodeToString(("test:test").getBytes());
            postURL.setHeader(HttpHeaders.ACCEPT, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.CONTENT_TYPE, String.valueOf(ContentType.APPLICATION_JSON));
            postURL.setHeader(HttpHeaders.AUTHORIZATION,"Basic " + encoding);


            client.execute(postURL);

        }catch (Exception e){
            _log.error(e.getMessage());

        }
    }
    @Reference
    JSONFactory jsonFactory;
    @Reference
    ListTypeEntryLocalService listTypeEntryLocalService;
    @Reference
    protected ObjectFieldBusinessTypeRegistry objectFieldBusinessTypeRegistry;
    @Reference
    protected Portal portal;

    @Reference
    protected UserLocalService userLocalService;
    @Reference
    protected ObjectScopeProviderRegistry objectScopeProviderRegistry;
    @Reference
    protected GroupLocalService groupLocalService;
    @Reference
    protected ObjectFieldLocalService objectFieldLocalService;

    @Reference
    protected CompanyLocalService companyLocalService;

    @Reference
    protected DDMExpressionFactory ddmExpressionFactory;

    @Reference
    protected DepotEntryLocalService depotEntryLocalService;



    @Reference
    protected Language language;

    @Reference
    protected ObjectEntryLocalService objectEntryLocalService;

    @Reference
    protected PermissionCheckerFactory permissionCheckerFactory;

    private boolean _hasPortletResourcePermission(
            ObjectDefinition objectDefinition, String scopeKey, User user,
            String actionId) {

        PortletResourcePermission portletResourcePermission =
                getPortletResourcePermission(objectDefinition);

        return portletResourcePermission.contains(
                PermissionCheckerFactoryUtil.create(user),
                getGroupId(objectDefinition, scopeKey,false), actionId);
    }

    protected Map<String, String> addDeleteAction(
            ObjectDefinition objectDefinition, String scopeKey, User user) {

        if (!_hasPortletResourcePermission(
                objectDefinition, scopeKey, user, ActionKeys.DELETE)) {

            return null;
        }

        return Collections.emptyMap();
    }

    protected PortletResourcePermission getPortletResourcePermission(
            ObjectDefinition objectDefinition) {

        ModelResourcePermission<com.liferay.object.model.ObjectEntry> modelResourcePermission =
                ModelResourcePermissionRegistryUtil.getModelResourcePermission(
                        objectDefinition.getClassName());

        return modelResourcePermission.getPortletResourcePermission();
    }

    protected void validateReadOnlyObjectFields(
            String externalReferenceCode, ObjectDefinition objectDefinition,
            com.liferay.object.rest.dto.v1_0.ObjectEntry objectEntry)
            throws Exception {

        Map<String, Object> values = new HashMap<>();

        if (externalReferenceCode != null) {
            com.liferay.object.model.ObjectEntry serviceBuilderObjectEntry =
                    objectEntryLocalService.fetchObjectEntry(
                            externalReferenceCode,
                            objectDefinition.getObjectDefinitionId());

            if (serviceBuilderObjectEntry == null) {
                return;
            }

            values.putAll(
                    objectEntryLocalService.getSystemValues(
                            serviceBuilderObjectEntry));
            values.putAll(
                    objectEntryLocalService.getValues(serviceBuilderObjectEntry));
        }

        ObjectFieldUtil.validateReadOnlyObjectFields(
                ddmExpressionFactory, values,
                objectFieldLocalService.getObjectFields(
                        objectDefinition.getObjectDefinitionId()),
                objectEntry.getProperties());
    }

}