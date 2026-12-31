Feature: Wallet & Ledger microservice admin RBAC verification

  Background:
    * url baseUrl

  Scenario: Unauthenticated wallet calls fail and admin ledger/dashboard guard residents
    * configure headers = null
    Given path '/api/wallet/admin/dashboard'
    When method GET
    Then match [401, 403] contains responseStatus

    Given path '/api/wallet/admin/dashboard'
    And header Authorization = 'Bearer ' + residentToken
    When method GET
    Then status 403

    Given path '/api/wallet/admin/dashboard'
    And header Authorization = 'Bearer ' + adminToken
    When method GET
    Then status 200

    Given path '/api/wallet/ledger'
    And header Authorization = 'Bearer ' + adminToken
    When method GET
    Then status 200
