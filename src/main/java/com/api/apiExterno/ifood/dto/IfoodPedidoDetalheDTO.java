package com.api.apiExterno.ifood.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IfoodPedidoDetalheDTO(
        String id,
        String orderType,
        CustomerDTO customer,
        List<ItemIfoodDTO> items,
        TotalDTO total,
        DeliveryDTO delivery,
        PaymentsDTO payments
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CustomerDTO(
            String name,
            PhoneDTO phone
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PhoneDTO(
            String number
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ItemIfoodDTO(
            String externalCode,
            String name,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal totalPrice
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TotalDTO(
            BigDecimal subTotal,
            BigDecimal deliveryFee,
            BigDecimal benefits,
            BigDecimal orderAmount
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DeliveryDTO(
            AddressDTO deliveryAddress
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AddressDTO(
            String streetName,
            String streetNumber,
            String complement,
            String neighborhood,
            String postalCode
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PaymentsDTO(
            List<PaymentMethodDTO> methods
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PaymentMethodDTO(
            String method
    ) {}
}
