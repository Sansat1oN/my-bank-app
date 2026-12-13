import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method POST()
        url '/api/transfers'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer front-ui-token'))
        }
        body(recipient: 'diana', amount: 100.01)
    }
    response {
        status 409
    }
}
