

package com.sps.object.custom.storage.filter.factory;

import com.liferay.object.constants.ObjectDefinitionConstants;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.rest.filter.factory.BaseFilterFactory;
import com.liferay.object.rest.filter.factory.FilterFactory;
import com.liferay.object.service.ObjectFieldLocalService;
import  com.sps.object.custom.storage.odata.filter.expression.SOSQLExpressionVisitorImpl;
import com.liferay.portal.odata.entity.EntityModel;
import com.liferay.portal.odata.filter.expression.ExpressionVisitor;

import com.sps.object.custom.storage.constants.CustomStorageConstants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Paulo Albuquerque
 */
@Component(
	property = "filter.factory.key=" + CustomStorageConstants.SPS_OBJECT_CUSTOM_STORAGE,
	service = FilterFactory.class
)
public class CustomFilterFactoryImpl
	extends BaseFilterFactory<String> implements FilterFactory<String> {

	@Override
	public ExpressionVisitor<?> getExpressionVisitor(
		EntityModel entityModel, ObjectDefinition objectDefinition) {

		return new SOSQLExpressionVisitorImpl(
			objectDefinition.getObjectDefinitionId(), objectFieldLocalService);
	}

    @Reference
    ObjectFieldLocalService objectFieldLocalService;
}