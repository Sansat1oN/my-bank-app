import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method PUT()
        url '/api/accounts/me'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer front-ui-token'))
        }
        body(lastName: '', firstName: 'Андрей', birthDate: '2001-01-01')
    }
    response {
        status 400
    }
}
