import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method GET()
        url '/api/accounts/recipients'
        headers {
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer front-ui-token'))
        }
    }
    response {
        status 200
        headers {
            contentType(applicationJson())
        }
        body([[login: 'diana', firstName: 'Диана', lastName: 'Соколова']])
    }
}
